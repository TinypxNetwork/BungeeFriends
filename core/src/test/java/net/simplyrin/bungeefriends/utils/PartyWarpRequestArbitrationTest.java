package net.simplyrin.bungeefriends.utils;

import static org.junit.Assert.*;

import java.io.File;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Logger;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.ProxyConfig;
import net.md_5.bungee.api.ProxyServer;
import net.md_5.bungee.api.ReconnectHandler;
import net.md_5.bungee.api.Title;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.config.ConfigurationAdapter;
import net.md_5.bungee.api.config.ServerInfo;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.connection.Server;
import net.md_5.bungee.api.plugin.Event;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.api.plugin.PluginDescription;
import net.md_5.bungee.api.plugin.PluginManager;
import net.md_5.bungee.api.scheduler.TaskScheduler;
import net.md_5.bungee.event.EventHandler;
import net.simplyrin.bungeefriends.Main;
import net.simplyrin.bungeefriends.api.event.PartyWarpEvent;
import net.simplyrin.bungeefriends.api.event.PartyWarpRequestEvent;
import net.simplyrin.bungeefriends.messages.MessageFrame.MessageId;
import net.simplyrin.bungeefriends.listeners.parties.PartyListener;
import net.md_5.bungee.api.event.PlayerDisconnectEvent;
import net.md_5.bungee.api.event.ServerSwitchEvent;
import net.simplyrin.bungeefriends.messages.MessageService;
import net.simplyrin.bungeefriends.tools.Priority;
import net.simplyrin.bungeefriends.tools.ThreadPool;

public class PartyWarpRequestArbitrationTest {
	@Rule public TemporaryFolder folder = new TemporaryFolder();
	private TestMain plugin;
	private PartyWarpManager manager;
	private Player leader;
	private Player member;
	private final BlockingQueue<PartyWarpEvent> notifications = new LinkedBlockingQueue<>();
	private final List<PartyWarpRequestEvent> requests = new ArrayList<>();
	private Consumer<PartyWarpRequestEvent> listener;

	@Before
	public void setUp() throws Exception {
		ThreadPool.start();
		plugin = new TestMain(new TestProxy(folder.getRoot()));
		leader = plugin.addPlayer("Leader", "game-1");
		member = plugin.addPlayer("Member", "lobby");
		plugin.set("Parties." + leader.id + ".Party-List", Collections.singletonList(member.id.toString()));
		plugin.set("Parties." + leader.id + ".Currently-Joined-Party", leader.id.toString());
		plugin.set("Parties." + member.id + ".Currently-Joined-Party", leader.id.toString());
		manager = new PartyWarpManager(plugin, event -> {
			if (event instanceof PartyWarpRequestEvent) {
				PartyWarpRequestEvent request = (PartyWarpRequestEvent) event;
				requests.add(request);
				if (listener != null) listener.accept(request);
			} else notifications.add((PartyWarpEvent) event);
		});
		plugin.warps = manager;
	}

	@After
	public void tearDown() {
		if (manager != null) manager.close();
		assertTrue(ThreadPool.shutdown());
	}

	private void start(boolean manual) {
		manager.startWarp(leader.player, plugin.parties.getPlayer(leader.id), manual);
	}

	@Test
	public void externalTakeoverKeepsIdentityWithoutDefaultTasksOrFeedback() {
		listener = event -> event.setCancelled(true);
		start(true);
		assertEquals(1, requests.size());
		assertTrue(manager.isCurrentRequest(leader.id, requests.get(0).getWarpId()));
		assertTrue(plugin.scheduled.isEmpty());
		assertTrue(plugin.feedback.isEmpty());
		assertNoDefaultNotification();
		assertTrue(member.connections.isEmpty());
	}

	@Test
	public void managedTargetWithoutTakeoverRefusesDefaultWarpAndReportsFailure() {
		plugin.config.getConfig().set("Plugin.Party-Warp.External-Managed-Servers", Collections.singletonList(" GAME-1 "));
		start(true);
		assertEquals(1, requests.size());
		assertFalse(manager.isCurrentRequest(leader.id, requests.get(0).getWarpId()));
		assertTrue(plugin.scheduled.isEmpty());
		assertEquals(Collections.singletonList(MessageId.PARTY_WARP_EXTERNAL_UNAVAILABLE), plugin.feedback);
		assertNoDefaultNotification();
	}

	@Test
	public void ordinaryWarpKeepsDelaysAndNotifiesWithSameIdentityThenCompletes() throws Exception {
		Player second = plugin.addPlayer("Second", "lobby");
		plugin.set("Parties." + second.id + ".Currently-Joined-Party", leader.id.toString());
		plugin.set("Parties." + leader.id + ".Party-List", Arrays.asList(member.id.toString(), second.id.toString()));
		listener = request -> {
			assertTrue(plugin.scheduled.isEmpty());
			assertTrue(plugin.feedback.isEmpty());
		};
		start(true);
		PartyWarpRequestEvent request = requests.get(0);
		PartyWarpEvent notification = notifications.poll(2, TimeUnit.SECONDS);
		assertNotNull(notification);
		assertEquals(request.getWarpId(), notification.getWarpId());
		assertEquals(request.getMemberUuids(), notification.getMemberUuids());
		assertEquals(PartyWarpEvent.Trigger.PARTY_COMMAND, notification.getTrigger());
		assertEquals(Arrays.asList(500L, 600L), plugin.delays);
		assertEquals(Collections.singletonList(MessageId.WARP_SUMMON), plugin.feedback);
		assertTrue(manager.isCurrentRequest(leader.id, request.getWarpId()));
		runScheduled();
		assertEquals(Collections.singletonList("game-1"), member.connections);
		assertEquals(Collections.singletonList("game-1"), second.connections);
		assertFalse(manager.isCurrentRequest(leader.id, request.getWarpId()));
	}

	@Test
	public void listenersCanAcquireManagerLockFromAnotherThread() {
		listener = request -> {
			try {
				assertTrue(CompletableFuture.supplyAsync(() -> manager.isCurrentRequest(leader.id, request.getWarpId()))
						.get(2, TimeUnit.SECONDS));
			} catch (Exception error) { throw new AssertionError("Request listeners must run outside the manager lock", error); }
			request.setCancelled(true);
		};
		start(true);
		assertTrue(plugin.scheduled.isEmpty());
	}

	@Test
	public void successiveExternalRequestsReplaceIdentityAndLinkToPredecessor() {
		listener = request -> request.setCancelled(true);
		start(true);
		UUID first = requests.get(0).getWarpId();
		start(true);
		assertEquals(first, requests.get(1).getPreviousWarpId());
		assertFalse(manager.isCurrentRequest(leader.id, first));
		assertTrue(manager.isCurrentRequest(leader.id, requests.get(1).getWarpId()));
		assertFalse(manager.isCurrentRequest(null, first));
		assertFalse(manager.isCurrentRequest(leader.id, null));
	}

	@Test
	public void revokedRequestsNeverReappearAsPredecessors() {
		listener = request -> request.setCancelled(true);
		start(true);
		UUID first = requests.get(0).getWarpId();
		manager.cancelFor(leader.id);
		start(true);
		assertNull(requests.get(1).getPreviousWarpId());
		assertFalse(manager.isCurrentRequest(leader.id, first));
	}

	@Test
	public void cancellationDuringArbitrationPreventsScheduling() {
		listener = request -> manager.cancelFor(leader.id);
		start(true);
		assertTrue(plugin.scheduled.isEmpty());
		assertTrue(plugin.feedback.isEmpty());
		assertFalse(manager.isCurrentRequest(leader.id, requests.get(0).getWarpId()));
	}

	@Test
	public void reloadDuringArbitrationPreventsScheduling() {
		listener = request -> plugin.config.reload();
		start(true);
		assertTrue(plugin.scheduled.isEmpty());
		assertFalse(manager.isCurrentRequest(leader.id, requests.get(0).getWarpId()));
	}

	@Test
	public void closeDuringArbitrationPreventsSchedulingAndFutureRequests() {
		listener = request -> manager.close();
		start(true);
		assertTrue(plugin.scheduled.isEmpty());
		assertFalse(manager.isCurrentRequest(leader.id, requests.get(0).getWarpId()));
		start(true);
		assertEquals(1, requests.size());
	}

	@Test
	public void reentrantRequestSurvivesOriginalDispatchFailure() {
		listener = request -> {
			if (requests.size() == 1) {
				start(true);
				throw new IllegalStateException("old dispatch failed");
			}
			request.setCancelled(true);
		};
		start(true);
		assertEquals(2, requests.size());
		assertEquals(requests.get(0).getWarpId(), requests.get(1).getPreviousWarpId());
		assertTrue(manager.isCurrentRequest(leader.id, requests.get(1).getWarpId()));
		assertTrue(plugin.scheduled.isEmpty());
	}

	@Test
	public void reentrantTakeoverCannotBeScheduledByOriginalUncancelledRequest() {
		listener = request -> {
			if (requests.size() == 1) start(false);
			else request.setCancelled(true);
		};
		start(true);
		assertTrue(manager.isCurrentRequest(leader.id, requests.get(1).getWarpId()));
		assertTrue(plugin.scheduled.isEmpty());
		assertTrue(plugin.feedback.isEmpty());
	}

	@Test
	public void failedDispatchRevokesOnlyThatRequest() {
		listener = request -> { throw new IllegalStateException("dispatch failed"); };
		start(true);
		assertFalse(manager.isCurrentRequest(leader.id, requests.get(0).getWarpId()));
		assertTrue(plugin.scheduled.isEmpty());
		assertTrue(plugin.feedback.isEmpty());
	}

	@Test
	public void externalRequestsWithNoTasksAreClearedByCancelAllAndReload() {
		listener = request -> request.setCancelled(true);
		start(true);
		manager.cancelAll();
		assertFalse(manager.isCurrentRequest(leader.id, requests.get(0).getWarpId()));
		start(true);
		plugin.config.reload();
		assertFalse(manager.isCurrentRequest(leader.id, requests.get(1).getWarpId()));
		start(true);
		manager.close();
		assertFalse(manager.isCurrentRequest(leader.id, requests.get(2).getWarpId()));
	}

	@Test
	public void disbandAndRebuildCannotRecoverExternalPredecessor() {
		listener = request -> request.setCancelled(true);
		start(true);
		plugin.parties.getPlayer(leader.id).disband();
		assertFalse(manager.isCurrentRequest(leader.id, requests.get(0).getWarpId()));
		plugin.set("Parties." + leader.id + ".Currently-Joined-Party", leader.id.toString());
		plugin.set("Parties." + member.id + ".Currently-Joined-Party", leader.id.toString());
		plugin.set("Parties." + leader.id + ".Party-List", Collections.singletonList(member.id.toString()));
		start(true);
		assertNull(requests.get(1).getPreviousWarpId());
	}

	@Test
	public void leaderDisconnectRevokesExternalRequest() {
		listener = request -> request.setCancelled(true);
		start(true);
		plugin.proxy.players.remove(leader.id);
		new PartyListener(plugin).onDisconnect(new PlayerDisconnectEvent(leader.player));
		assertFalse(manager.isCurrentRequest(leader.id, requests.get(0).getWarpId()));
	}

	@Test
	public void staleDefaultCallbackCannotConnectOrDeleteReplacementRequest() {
		start(false);
		Runnable old = plugin.scheduled.values().iterator().next();
		listener = request -> request.setCancelled(true);
		start(true);
		old.run();
		assertTrue(member.connections.isEmpty());
		assertTrue(manager.isCurrentRequest(leader.id, requests.get(1).getWarpId()));
	}

	@Test
	public void blockedAndDisabledWarpsNeverReachArbitration() {
		plugin.config.getConfig().set("Plugin.Party-Warp.Server-Blocklist", Collections.singletonList(" GAME-1 "));
		start(true);
		assertTrue(requests.isEmpty());
		plugin.config.getConfig().set("Plugin.Party-Warp.Enable-Server-Blocklist", false);
		plugin.config.getConfig().set("Plugin.Enable-Party-Warp", false);
		start(true);
		assertTrue(requests.isEmpty());
		assertTrue(plugin.scheduled.isEmpty());
	}

	@Test
	public void memberSnapshotFiltersInvalidIdsAndLeaderAndDoesNotFollowLaterChanges() {
		plugin.set("Parties." + leader.id + ".Party-List", Arrays.asList(null, "invalid", leader.id.toString(), member.id.toString()));
		listener = request -> {
			plugin.set("Parties." + leader.id + ".Party-List", Collections.emptyList());
			request.setCancelled(true);
		};
		start(true);
		assertEquals(Collections.singletonList(member.id), requests.get(0).getMemberUuids());
	}

	@Test
	public void emptyPartyRevokesPreviousRequestWithoutEmittingAnother() {
		listener = request -> request.setCancelled(true);
		start(true);
		plugin.set("Parties." + leader.id + ".Party-List", Collections.singletonList(leader.id.toString()));
		start(true);
		assertEquals(1, requests.size());
		assertFalse(manager.isCurrentRequest(leader.id, requests.get(0).getWarpId()));
	}

	@Test
	public void targetOrFeatureChangesDuringArbitrationPreventDefaultScheduling() {
		listener = request -> leader.serverName = "other";
		start(false);
		assertTrue(plugin.scheduled.isEmpty());
		leader.serverName = "game-1";
		listener = request -> plugin.config.getConfig().set("Plugin.Enable-Party-Warp", false);
		start(false);
		assertTrue(plugin.scheduled.isEmpty());
		assertFalse(manager.isCurrentRequest(leader.id, requests.get(1).getWarpId()));
	}

	@Test
	public void defaultCallbacksRecheckMemberEligibility() {
		start(false);
		plugin.set("Parties." + member.id + ".Currently-Joined-Party", "NONE");
		runScheduled();
		assertTrue(member.connections.isEmpty());
		assertFalse(manager.isCurrentRequest(leader.id, requests.get(0).getWarpId()));
	}

	@Test
	public void autoFollowRetainsLobbyFilterAndNeverSendsLeaderSummon() throws Exception {
		PartyListener parties = new PartyListener(plugin);
		leader.serverName = "Lobby-2";
		parties.onSwitch(new ServerSwitchEvent(leader.player, null));
		assertTrue(requests.isEmpty());
		leader.serverName = "game-1";
		parties.onSwitch(new ServerSwitchEvent(leader.player, null));
		assertEquals(PartyWarpEvent.Trigger.LEADER_SERVER_SWITCH, requests.get(0).getTrigger());
		assertNotNull(notifications.poll(2, TimeUnit.SECONDS));
		assertTrue(plugin.feedback.isEmpty());
		runScheduled();
		assertEquals(Collections.singletonList(MessageId.WARP_SENDING), plugin.feedback);
	}

	@Test
	public void nativeListenerFailureStillCannotDefaultConnectToManagedTarget() {
		plugin.config.getConfig().set("Plugin.Party-Warp.External-Managed-Servers", Collections.singletonList("game-1"));
		ThrowingListener failing = new ThrowingListener();
		plugin.proxy.plugins.registerListener(plugin, failing);
		manager = new PartyWarpManager(plugin);
		plugin.warps = manager;
		start(true);
		assertNotNull(failing.request);
		assertFalse(manager.isCurrentRequest(leader.id, failing.request.getWarpId()));
		assertTrue(plugin.scheduled.isEmpty());
		assertEquals(Collections.singletonList(MessageId.PARTY_WARP_EXTERNAL_UNAVAILABLE), plugin.feedback);
	}

	@Test
	public void ordinaryManualConfirmationStillRequiresTwoMatchingCommands() {
		plugin.config.getConfig().set("Plugin.Party-Warp.Enable-Confirmation", true);
		plugin.config.getConfig().set("Plugin.Party-Warp.Game-Servers", Collections.singletonList("arena"));
		member.serverName = "arena";
		assertFalse(manager.confirmOrPrompt(leader.player, plugin.parties.getPlayer(leader.id), plugin.messages));
		assertEquals(Collections.singletonList(MessageId.WARP_CONFIRM), plugin.feedback);
		assertTrue(manager.confirmOrPrompt(leader.player, plugin.parties.getPlayer(leader.id), plugin.messages));
	}

	@Test
	public void managedManualConfirmationBypassesCorePromptAndClearsOldConfirmation() {
		plugin.config.getConfig().set("Plugin.Party-Warp.Enable-Confirmation", true);
		plugin.config.getConfig().set("Plugin.Party-Warp.Game-Servers", Collections.singletonList("arena"));
		plugin.config.getConfig().set("Plugin.Party-Warp.External-Managed-Servers", Collections.singletonList("managed"));
		member.serverName = "arena";
		assertFalse(manager.confirmOrPrompt(leader.player, plugin.parties.getPlayer(leader.id), plugin.messages));
		plugin.feedback.clear();
		leader.serverName = "managed";
		assertTrue(manager.confirmOrPrompt(leader.player, plugin.parties.getPlayer(leader.id), plugin.messages));
		assertTrue(plugin.feedback.isEmpty());
		listener = request -> request.setCancelled(true);
		start(true);
		assertTrue(manager.isCurrentRequest(leader.id, requests.get(0).getWarpId()));
		leader.serverName = "game-1";
		assertFalse(manager.confirmOrPrompt(leader.player, plugin.parties.getPlayer(leader.id), plugin.messages));
	}

	@Test
	public void schedulingFailureCancelsPartialTasksAndNeverAnnouncesSummon() {
		Player second = plugin.addPlayer("Second", "lobby");
		plugin.set("Parties." + leader.id + ".Party-List", Arrays.asList(member.id.toString(), second.id.toString()));
		plugin.failScheduleAt = 1;
		start(true);
		assertFalse(manager.isCurrentRequest(leader.id, requests.get(0).getWarpId()));
		assertTrue(plugin.scheduled.isEmpty());
		assertTrue(plugin.feedback.isEmpty());
		assertNoDefaultNotification();
	}

	private void assertNoDefaultNotification() {
		// Drain work first so an incorrectly queued asynchronous notification cannot arrive after the assertion.
		assertTrue(ThreadPool.shutdown());
		assertTrue(notifications.isEmpty());
	}

	public static final class ThrowingListener implements Listener {
		PartyWarpRequestEvent request;
		@EventHandler public void onRequest(PartyWarpRequestEvent request) {
			this.request = request;
			throw new IllegalStateException("native listener failed");
		}
	}

	private void runScheduled() {
		List<Runnable> actions = new ArrayList<>(plugin.scheduled.values());
		plugin.scheduled.clear();
		for (Runnable action : actions) action.run();
	}

	private static final class Player {
		final UUID id = UUID.randomUUID();
		final String name;
		final ProxiedPlayer player;
		final List<String> connections = new ArrayList<>();
		String serverName;
		Player(String name, String serverName) {
			this.name = name;
			this.serverName = serverName;
			ServerInfo info = proxy(ServerInfo.class, (method, args) -> {
				if (method.equals("getName")) return this.serverName;
				return null;
			});
			Server server = proxy(Server.class, (method, args) -> method.equals("getInfo") ? info : null);
			player = proxy(ProxiedPlayer.class, (method, args) -> {
				switch (method) {
				case "getUniqueId": return id;
				case "getName": return name;
				case "getServer": return server;
				case "isConnected": return true;
				case "hasPermission": return true;
				case "connect": connections.add(((ServerInfo) args[0]).getName()); return null;
				default: return null;
				}
			});
		}
	}

	private interface Invocation { Object call(String method, Object[] args); }
	private static <T> T proxy(Class<T> type, Invocation invocation) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (instance, method, args) -> {
			if (method.getName().equals("hashCode")) return System.identityHashCode(instance);
			if (method.getName().equals("equals")) return instance == args[0];
			if (method.getName().equals("toString")) return type.getSimpleName();
			return invocation.call(method.getName(), args);
		}));
	}

	private static final class TestMain extends Main {
		final TestProxy proxy;
		final ConfigManager config;
		final DataManager data;
		final PlayerManager players;
		final FriendManager friends;
		final PartyManager parties;
		final MessageService messages;
		final Map<String, Runnable> scheduled = new LinkedHashMap<>();
		final List<Long> delays = new ArrayList<>();
		final List<MessageId> feedback = new ArrayList<>();
		int failScheduleAt = -1;
		PartyWarpManager warps;
		TestMain(TestProxy proxy) {
			super(proxy, new PluginDescription());
			this.proxy = proxy;
			config = new ConfigManager(this);
			data = new DataManager(this);
			players = new PlayerManager(this);
			friends = new FriendManager(this);
			parties = new PartyManager(this);
			messages = new MessageService(this);
		}
		Player addPlayer(String name, String server) {
			Player player = new Player(name, server);
			proxy.players.put(player.id, player.player);
			set("Parties." + player.id + ".Name", name);
			set("Player." + player.id + ".Name", name);
			set("Player." + player.id + ".Prefix", "&7");
			return player;
		}
		@Override public ProxyServer getProxy() { return proxy; }
		@Override public PluginDescription getDescription() {
			PluginDescription description = new PluginDescription();
			description.setName("BungeeFriends-test");
			return description;
		}
		@Override public Logger getLogger() { return Logger.getLogger("PartyWarpTest"); }
		@Override public ConfigManager getConfigManager() { return config; }
		@Override public DataManager getDataManager() { return data; }
		@Override public PlayerManager getPlayerManager() { return players; }
		@Override public FriendManager getFriendManager() { return friends; }
		@Override public PartyManager getPartyManager() { return parties; }
		@Override public PartyWarpManager getPartyWarpManager() { return warps; }
		@Override public MessageService getMessageService() { return messages; }
		@Override public Priority getPriority() { return new Priority(this); }
		@Override public String getString(String key) {
			return key.startsWith("Parties.") || key.startsWith("Player.") ? data.getConfig().getString(key) : super.getString(key);
		}
		@Override public List<String> getStringList(String key) {
			return key.startsWith("Parties.") || key.startsWith("Player.") ? data.getConfig().getStringList(key) : super.getStringList(key);
		}
		@Override public void set(String key, String value) {
			if (key.startsWith("Parties.") || key.startsWith("Player.")) data.getConfig().set(key, value);
			else super.set(key, value);
		}
		@Override public void set(String key, List<String> value) {
			if (key.startsWith("Parties.") || key.startsWith("Player.")) data.getConfig().set(key, value);
			else super.set(key, value);
		}
		@Override public void set(String key, boolean value) {
			if (key.startsWith("Parties.") || key.startsWith("Player.")) data.getConfig().set(key, value);
			else super.set(key, value);
		}
		@Override public void reloadPartyFeatures() { }
		@Override public void scheduleExpiry(String key, Runnable action, long delay, TimeUnit unit) {
			if (delays.size() == failScheduleAt) throw new IllegalStateException("scheduler unavailable");
			scheduled.put(key, action);
			delays.add(unit.toMillis(delay));
		}
		@Override public void cancelExpiry(String key) { scheduled.remove(key); }
		@Override public void infoFramed(ProxiedPlayer player, String text, MessageId id) { feedback.add(id); }
	}

	private static final class TestProxy extends ProxyServer {
		final File folder;
		final Map<UUID, ProxiedPlayer> players = new HashMap<>();
		final PluginManager plugins = new PluginManager(this);
		TestProxy(File folder) { this.folder = folder; }
		@Override public File getPluginsFolder() { return folder; }
		@Override public ProxiedPlayer getPlayer(UUID id) { return players.get(id); }
		@Override public ProxiedPlayer getPlayer(String name) { return null; }
		@Override public Collection<ProxiedPlayer> getPlayers() { return players.values(); }
		@Override public PluginManager getPluginManager() { return plugins; }
		@Override public Logger getLogger() { return Logger.getLogger("PartyWarpTest"); }
		@Override public String getName() { return "test"; }
		@Override public String getVersion() { return "test"; }
		@Override public String getTranslation(String key, Object... args) { return key; }
		@Override public Map<String, ServerInfo> getServers() { return Collections.emptyMap(); }
		@Override public ServerInfo getServerInfo(String name) { return null; }
		@Override public ConfigurationAdapter getConfigurationAdapter() { return null; }
		@Override public void setConfigurationAdapter(ConfigurationAdapter adapter) { }
		@Override public ReconnectHandler getReconnectHandler() { return null; }
		@Override public void setReconnectHandler(ReconnectHandler handler) { }
		@Override public void stop() { }
		@Override public void stop(String reason) { }
		@Override public void registerChannel(String channel) { }
		@Override public void unregisterChannel(String channel) { }
		@Override public Collection<String> getChannels() { return Collections.emptyList(); }
		@Override public String getGameVersion() { return "test"; }
		@Override public int getProtocolVersion() { return 0; }
		@Override public ServerInfo constructServerInfo(String name, InetSocketAddress address, String motd, boolean restricted) { return null; }
		@Override public ServerInfo constructServerInfo(String name, SocketAddress address, String motd, boolean restricted) { return null; }
		@Override public CommandSender getConsole() { return null; }
		@Override public TaskScheduler getScheduler() { return null; }
		@Override public int getOnlineCount() { return players.size(); }
		@Override public void broadcast(String message) { }
		@Override public void broadcast(BaseComponent... message) { }
		@Override public void broadcast(BaseComponent message) { }
		@Override public Collection<String> getDisabledCommands() { return Collections.emptyList(); }
		@Override public ProxyConfig getConfig() { return null; }
		@Override public Collection<ProxiedPlayer> matchPlayer(String name) { return Collections.emptyList(); }
		@Override public Title createTitle() { return null; }
	}
}
