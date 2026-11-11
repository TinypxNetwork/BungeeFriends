package net.simplyrin.bungeefriends.utils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.logging.Level;

import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.plugin.Event;
import net.simplyrin.bungeefriends.Main;
import net.simplyrin.bungeefriends.api.event.PartyWarpEvent;
import net.simplyrin.bungeefriends.api.event.PartyWarpRequestEvent;
import net.simplyrin.bungeefriends.messages.MessageFrame;
import net.simplyrin.bungeefriends.tools.ThreadPool;
import net.simplyrin.bungeefriends.messages.MessageService;
import net.simplyrin.bungeefriends.utils.PartyManager.PartyUtils;

public class PartyWarpManager {
	private final Main plugin;
	private final Consumer<Event> eventBus;
	private final ConcurrentHashMap<UUID, Confirmation> confirmations = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<UUID, Long> generations = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<UUID, UUID> requestIds = new ConcurrentHashMap<>();
	private final AtomicLong nextGeneration = new AtomicLong();
	private final ConcurrentHashMap<UUID, Set<String>> tasks = new ConcurrentHashMap<>();
	private volatile boolean closed;

	public PartyWarpManager(Main plugin) {
		this(plugin, event -> plugin.getProxy().getPluginManager().callEvent(event));
	}

	/** The supplied event bus must finish all request listeners before returning. */
	public PartyWarpManager(Main plugin, Consumer<Event> eventBus) {
		this.plugin = java.util.Objects.requireNonNull(plugin, "plugin");
		this.eventBus = java.util.Objects.requireNonNull(eventBus, "eventBus");
	}

	public synchronized boolean confirmOrPrompt(ProxiedPlayer leader, PartyUtils party, MessageService messages) {
		UUID leaderId = leader.getUniqueId();
		String destination = leader.getServer().getInfo().getName();
		if (isExternallyManaged(destination) || !plugin.getBoolean("Plugin.Party-Warp.Enable-Confirmation")) {
			confirmations.remove(leaderId);
			return true;
		}
		Set<String> gameMembers = gameMembers(leaderId, party.getParties());
		if (gameMembers.isEmpty()) {
			confirmations.remove(leaderId);
			return true;
		}
		Confirmation current = confirmations.get(leaderId);
		if (current != null && current.expiresAt >= System.currentTimeMillis()
				&& current.destination.equalsIgnoreCase(destination) && current.gameMembers.equals(gameMembers)
				&& confirmations.remove(leaderId, current)) return true;

		int timeoutTicks = plugin.getInt("Plugin.Party-Warp.Confirm-Timeout-Ticks", 200);
		confirmations.put(leaderId, new Confirmation(destination, gameMembers,
				System.currentTimeMillis() + TickDuration.toMillis(timeoutTicks)));
		Set<String> servers = new HashSet<>();
		for (String entry : gameMembers) servers.add(plugin.getServerName(entry.substring(entry.indexOf('@') + 1)));
		plugin.infoFramed(leader, messages.format("Warp.Confirm",
				"count", String.valueOf(gameMembers.size()),
				"servers", String.join(", ", servers),
				"duration", TickDuration.format(timeoutTicks, messages)), MessageFrame.MessageId.WARP_CONFIRM);
		return false;
	}

	public void startWarp(ProxiedPlayer leader, PartyUtils party, boolean manual) {
		if (closed || !plugin.getBoolean("Plugin.Enable-Party-Warp") || leader == null || party == null
				|| leader.getServer() == null || leader.getServer().getInfo() == null) return;
		UUID leaderId = leader.getUniqueId();
		String destination = leader.getServer().getInfo().getName();
		if (destination == null || destination.trim().isEmpty() || plugin.isPartyWarpBlocked(destination)) return;
		List<UUID> plannedMembers = new ArrayList<>();
		for (String member : new ArrayList<>(party.getParties())) {
			if (member == null) continue;
			try {
				UUID memberId = UUID.fromString(member);
				if (!memberId.equals(leaderId)) plannedMembers.add(memberId);
			} catch (IllegalArgumentException ignored) { }
		}
		final long generation;
		final PartyWarpRequestEvent request;
		synchronized (this) {
			if (closed) return;
			UUID previousWarpId = requestIds.get(leaderId);
			cancelFor(leaderId);
			if (plannedMembers.isEmpty()) return;
			generation = nextGeneration.incrementAndGet();
			request = new PartyWarpRequestEvent(UUID.randomUUID(), leaderId, leader.getName(), destination,
					manual ? PartyWarpEvent.Trigger.PARTY_COMMAND : PartyWarpEvent.Trigger.LEADER_SERVER_SWITCH,
					plannedMembers, previousWarpId);
			generations.put(leaderId, generation);
			requestIds.put(leaderId, request.getWarpId());
		}
		try {
			eventBus.accept(request);
		} catch (RuntimeException error) {
			synchronized (this) { clearIfCurrent(leaderId, generation, request.getWarpId()); }
			plugin.getLogger().log(Level.WARNING, "Could not dispatch party warp request: " + request.getWarpId(), error);
			return;
		}
		synchronized (this) {
			if (!isCurrentGeneration(leaderId, generation, request.getWarpId())) return;
			if (request.isCancelled()) {
				// External work has no default tasks, but still needs a revocable identity.
				generations.remove(leaderId, generation);
				return;
			}
			if (isExternallyManaged(destination)) {
				clearIfCurrent(leaderId, generation, request.getWarpId());
				plugin.getLogger().warning("No external handler claimed party warp " + request.getWarpId() + " to " + destination);
				plugin.infoFramed(leader, plugin.getMessageService().getString("Warp.External-Unavailable"),
						MessageFrame.MessageId.PARTY_WARP_EXTERNAL_UNAVAILABLE);
				return;
			}
			if (!plugin.getBoolean("Plugin.Enable-Party-Warp") || plugin.isPartyWarpBlocked(destination)
					|| leader.getServer() == null || leader.getServer().getInfo() == null
					|| !destination.equalsIgnoreCase(leader.getServer().getInfo().getName())) {
				clearIfCurrent(leaderId, generation, request.getWarpId());
				return;
			}
			scheduleDefaultWarp(leader, request, generation, manual);
		}
	}

	/** Called only while holding the manager lock, after arbitration. */
	private void scheduleDefaultWarp(ProxiedPlayer leader, PartyWarpRequestEvent request, long generation, boolean manual) {
		UUID leaderId = request.getLeaderUuid();
		UUID warpId = request.getWarpId();
		String destination = request.getTargetServer();
		Set<String> scheduled = ConcurrentHashMap.newKeySet();
		tasks.put(leaderId, scheduled);
		long initial = TickDuration.toMillis(plugin.getInt("Plugin.Party-Warp.Initial-Delay-Ticks", 10));
		long interval = TickDuration.toMillis(plugin.getInt("Plugin.Party-Warp.Member-Interval-Ticks", 2));
		int index = 0;
		for (UUID memberId : request.getMemberUuids()) {
			String key = "warp:" + leaderId + ":" + warpId + ":" + memberId;
			scheduled.add(key);
			long delay = initial + interval * index++;
			try {
				plugin.scheduleExpiry(key, () -> {
					synchronized (PartyWarpManager.this) {
						scheduled.remove(key);
						try {
							connectIfCurrent(leaderId, memberId, destination, generation, manual);
						} catch (RuntimeException e) {
							plugin.getLogger().warning("Party warp failed for " + memberId + ": " + e.getMessage());
						} finally {
							if (scheduled.isEmpty() && tasks.remove(leaderId, scheduled))
								clearIfCurrent(leaderId, generation, warpId);
						}
					}
				}, delay, TimeUnit.MILLISECONDS);
			} catch (RuntimeException e) {
				clearIfCurrent(leaderId, generation, warpId);
				plugin.getLogger().warning("Could not schedule party warp: " + e.getMessage());
				return;
			}
		}
		if (isCurrentGeneration(leaderId, generation, warpId)) {
			PartyWarpEvent event = new PartyWarpEvent(warpId, leaderId, request.getLeaderName(), destination,
					request.getTrigger(), request.getMemberUuids());
			try {
				ThreadPool.runAsync(() -> {
					if (!closed && Long.valueOf(generation).equals(generations.get(leaderId)))
						eventBus.accept(event);
				});
			} catch (java.util.concurrent.RejectedExecutionException e) {
				plugin.getLogger().warning("Party warp event queue is full: " + event.getWarpId());
			}
			if (manual) plugin.infoFramed(leader, plugin.getMessageService().format("Warp.Summon", "displayName",
					plugin.getFriendManager().getPlayer(leader).getDisplayName()), MessageFrame.MessageId.WARP_SUMMON);
		}
	}

	/** Identity only: external handlers must also validate players, party and destination. */
	public synchronized boolean isCurrentRequest(UUID leaderId, UUID warpId) {
		return !closed && leaderId != null && warpId != null && warpId.equals(requestIds.get(leaderId));
	}

	private boolean isCurrentGeneration(UUID leaderId, long generation, UUID warpId) {
		return !closed && Long.valueOf(generation).equals(generations.get(leaderId))
				&& warpId.equals(requestIds.get(leaderId));
	}

	private void clearIfCurrent(UUID leaderId, long generation, UUID warpId) {
		if (isCurrentGeneration(leaderId, generation, warpId)) cancelFor(leaderId);
	}

	private boolean isExternallyManaged(String destination) {
		if (destination == null) return false;
		for (String server : plugin.getStringList("Plugin.Party-Warp.External-Managed-Servers")) {
			if (server != null && destination.equalsIgnoreCase(server.trim())) return true;
		}
		return false;
	}

	private void connectIfCurrent(UUID leaderId, UUID memberId, String destination, long generation, boolean manual) {
		if (closed || !plugin.getBoolean("Plugin.Enable-Party-Warp")
				|| !Long.valueOf(generation).equals(generations.get(leaderId))
				|| plugin.isPartyWarpBlocked(destination)) return;
		ProxiedPlayer leader = plugin.getProxy().getPlayer(leaderId);
		ProxiedPlayer member = plugin.getProxy().getPlayer(memberId);
		if (leader == null || member == null || leader.getServer() == null || member.getServer() == null
				|| leader.getServer().getInfo() == null || member.getServer().getInfo() == null
				|| !destination.equalsIgnoreCase(leader.getServer().getInfo().getName())
				|| destination.equalsIgnoreCase(member.getServer().getInfo().getName())
				|| !leaderId.toString().equals(plugin.getString("Parties." + leaderId + ".Currently-Joined-Party"))
				|| !leaderId.toString().equals(plugin.getString("Parties." + memberId + ".Currently-Joined-Party"))
				|| !plugin.getStringList("Parties." + leaderId + ".Party-List").contains(memberId.toString())) return;
		MessageService messages = plugin.getMessageService();
		if (manual) {
			plugin.infoFramed(member, messages.format("Warp.Summon", "displayName",
					plugin.getFriendManager().getPlayer(leader).getDisplayName()), MessageFrame.MessageId.WARP_SUMMON);
		} else {
			plugin.infoFramed(member, messages.format("Warp.Sending", "server", plugin.getServerName(destination)),
					MessageFrame.MessageId.WARP_SENDING);
		}
		member.connect(leader.getServer().getInfo());
	}

	private Set<String> gameMembers(UUID leaderId, List<String> members) {
		Set<String> result = new HashSet<>();
		Set<String> gameServers = new HashSet<>();
		for (String server : plugin.getStringList("Plugin.Party-Warp.Game-Servers"))
			gameServers.add(server.trim().toLowerCase(Locale.ROOT));
		for (String member : members) {
			UUID memberId;
			try { memberId = UUID.fromString(member); } catch (IllegalArgumentException e) { continue; }
			if (memberId.equals(leaderId)) continue;
			ProxiedPlayer player = plugin.getProxy().getPlayer(memberId);
			if (player == null || player.getServer() == null || player.getServer().getInfo() == null
					|| !leaderId.toString().equals(plugin.getString("Parties." + memberId + ".Currently-Joined-Party"))) continue;
			String server = player.getServer().getInfo().getName();
			if (server != null && gameServers.contains(server.toLowerCase(Locale.ROOT))) result.add(memberId + "@" + server);
		}
		return result;
	}

	public synchronized void cancelFor(UUID leaderId) {
		if (leaderId == null) return;
		confirmations.remove(leaderId);
		generations.remove(leaderId);
		requestIds.remove(leaderId);
		Set<String> scheduled = tasks.remove(leaderId);
		if (scheduled != null) for (String key : scheduled) plugin.cancelExpiry(key);
	}

	public synchronized void cancelAll() {
		Set<UUID> leaders = new HashSet<>(generations.keySet());
		leaders.addAll(requestIds.keySet());
		leaders.addAll(tasks.keySet());
		for (UUID leader : leaders) cancelFor(leader);
		confirmations.clear();
	}

	public synchronized void close() {
		closed = true;
		cancelAll();
	}

	private static final class Confirmation {
		final String destination;
		final Set<String> gameMembers;
		final long expiresAt;
		Confirmation(String destination, Set<String> gameMembers, long expiresAt) {
			this.destination = destination;
			this.gameMembers = gameMembers;
			this.expiresAt = expiresAt;
		}
	}
}
