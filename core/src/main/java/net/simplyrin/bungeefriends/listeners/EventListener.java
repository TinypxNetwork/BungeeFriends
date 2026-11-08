package net.simplyrin.bungeefriends.listeners;

import java.util.HashMap;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.event.ChatEvent;
import net.md_5.bungee.api.event.PlayerDisconnectEvent;
import net.md_5.bungee.api.event.PostLoginEvent;
import net.md_5.bungee.api.event.ServerSwitchEvent;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.event.EventHandler;
import net.simplyrin.bungeefriends.Main;
import net.simplyrin.bungeefriends.messages.MessageFrame;
import net.simplyrin.bungeefriends.messages.Messages;
import net.simplyrin.bungeefriends.messages.Permissions;
import net.simplyrin.bungeefriends.utils.FriendManager.FriendUtils;
import net.simplyrin.bungeefriends.messages.MessageService;
import net.simplyrin.bungeefriends.utils.MessageBuilder;
import net.simplyrin.bungeefriends.utils.MessageFormatter;
import net.simplyrin.bungeefriends.utils.MessageOrder;

/**
 * Created by SimplyRin on 2018/07/03.
 *
 * author: SimplyRin
 * license: LGPL v3
 * copyright: Copyright (c) 2021 SimplyRin
 */
public class EventListener implements Listener {
	private final Set<UUID> silentStatusSessions = ConcurrentHashMap.newKeySet();

	private Main plugin;

	public EventListener(Main plugin) {
		this.plugin = plugin;
	}

	@EventHandler
	public void onLogin(PostLoginEvent event) {
		ProxiedPlayer player = event.getPlayer();

		FriendUtils myFriends = this.plugin.getFriendManager().getPlayer(player);
		boolean hidden = this.plugin.getBoolean("Plugin.Enable-Status") && this.plugin.getStatusManager().getStatus(player.getUniqueId())
				== net.simplyrin.bungeefriends.utils.StatusManager.Status.APPEAR_OFFLINE;
		if (hidden) silentStatusSessions.add(player.getUniqueId());
		else silentStatusSessions.remove(player.getUniqueId());

		this.plugin.set("Player." + player.getUniqueId().toString() + ".Name", player.getName());

		this.plugin.set("Name." + player.getName().toLowerCase(), player.getUniqueId().toString());
		this.plugin.set("UUID." + player.getUniqueId().toString(), player.getName().toLowerCase());

		for (ProxiedPlayer target : this.plugin.getProxy().getPlayers()) {
			if (!player.equals(target)) {
				if (!hidden && this.plugin.areFriendNotificationsEnabled(target.getUniqueId())
						&& myFriends.getFriends().contains(target.getUniqueId().toString())) {
					MessageService targetMessages = this.plugin.getMessageService();
					this.plugin.infoFramed(target, targetMessages.format("Friends.Join", "displayName", myFriends.getDisplayNameFor(target.getUniqueId())), MessageFrame.MessageId.FRIEND_JOINED);
				}
			}
		}
		for (UUID requester : this.plugin.getPendingFriendRequesters(player.getUniqueId())) {
			FriendUtils requesterFriends = this.plugin.getFriendManager().getPlayer(requester);
			String createdAt = this.plugin.getFriendRequestCreatedAt(requester, player.getUniqueId());
			TextComponent accept = MessageBuilder.get(MessageOrder.withoutLeadingLineBreak(this.plugin.getMessageService().getString("Add.Accept.Prefix")),
					"/friend accept " + requesterFriends.getName(), ChatColor.GREEN, this.plugin.getMessageService().getString("Add.Accept.Message"), true);
			TextComponent deny = MessageBuilder.get(this.plugin.getMessageService().getString("Add.Deny.Prefix"),
					"/friend deny " + requesterFriends.getName(), ChatColor.GREEN, this.plugin.getMessageService().getString("Add.Deny.Message"), true);
			TextComponent ignore = MessageBuilder.get(this.plugin.getMessageService().getString("Add.Ignore.Prefix"),
					"/friend ignore add " + requesterFriends.getName(), ChatColor.GREEN, this.plugin.getMessageService().getString("Add.Ignore.Message"), true);
			TextComponent actions = MessageBuilder.append(new TextComponent(), accept,
					MessageBuilder.get("&r &8- &r", null, ChatColor.DARK_GRAY, null, false), deny,
					MessageBuilder.get("&r &8- &r", null, ChatColor.DARK_GRAY, null, false), ignore);
			MessageOrder.sendPlayer(this.plugin, player, this.plugin.getMessageService(), "Friend-Request-Received",
					MessageFrame.MessageId.FRIEND_REQUEST_REMINDER,
					MessageFormatter.values("displayName", requesterFriends.getDisplayNameFor(player.getUniqueId())),
					Collections.singletonMap("@actions", MessageOrder.Block.components(Collections.singletonList(actions), true)), Collections.emptySet());
		}
	}

	@EventHandler
	public void onDisconnect(PlayerDisconnectEvent event) {
		ProxiedPlayer player = event.getPlayer();
		this.plugin.set("Player." + player.getUniqueId() + ".LastOnline", String.valueOf(System.currentTimeMillis()));
		this.plugin.getStatusCommand().cancel(player.getUniqueId());
		FriendUtils myFriends = this.plugin.getFriendManager().getPlayer(player);
		boolean hidden = silentStatusSessions.contains(player.getUniqueId());

		this.previousServer.put(player.getUniqueId().toString(), null);
		silentStatusSessions.remove(player.getUniqueId());

		for (ProxiedPlayer target : this.plugin.getProxy().getPlayers()) {
			if (!player.equals(target)) {
				if (!hidden && this.plugin.areFriendNotificationsEnabled(target.getUniqueId())
						&& myFriends.getFriends().contains(target.getUniqueId().toString())) {
					MessageService targetMessages = this.plugin.getMessageService();
					this.plugin.infoFramed(target, targetMessages.format("Friends.Quit", "displayName", myFriends.getDisplayNameFor(target.getUniqueId())), MessageFrame.MessageId.FRIEND_QUIT);
				}
			}
		}
	}

	@EventHandler
	public void onChat(ChatEvent event) {
		if (!(event.getSender() instanceof ProxiedPlayer)) {
			return;
		}

		if (event.isCommand()) {
			return;
		}

		if (this.plugin.getChatCommand() == null) {
			return;
		}

		ProxiedPlayer player = (ProxiedPlayer) event.getSender();

		if (this.plugin.getChatCommand().isGlobalMessage(player.getUniqueId(), event.getMessage())) return;
		String channel = this.plugin.getChatCommand().getChannels().get(player.getUniqueId());
		if (channel == null) {
			return;
		}

		if (!channel.equalsIgnoreCase(net.simplyrin.bungeefriends.commands.ChatCommand.CHANNEL_PARTY)) {
			if (!this.plugin.getChatCommand().canUseChannel(player, channel)) {
				event.setCancelled(true);
				this.plugin.getChatCommand().getChannels().remove(player.getUniqueId());
				this.plugin.infoFramed(player, this.plugin.getMessageService().getString("Chat.No-Permission"), MessageFrame.MessageId.CHAT_NO_PERMISSION);
				return;
			}
			event.setCancelled(true);

			FriendUtils myFriends = plugin.getFriendManager().getPlayer(player);
			for (ProxiedPlayer oPlayer : this.plugin.getProxy().getPlayers()) {
				if (this.plugin.getChatCommand().canReceiveChannel(oPlayer, channel)
						|| (channel.equalsIgnoreCase("Staff") && oPlayer.hasPermission(Permissions.ADMIN))) {
					MessageService messages = this.plugin.getMessageService();

					String prefix = this.plugin.getChatCommand().getChannelDisplay(channel);
					this.plugin.info(oPlayer, prefix + " > " + myFriends.getDisplayNameFor(oPlayer.getUniqueId()) + "&f: " + event.getMessage());
				}
			}
			return;
		}
	}

	private HashMap<String, String> previousServer = new HashMap<>();

	@EventHandler
	public void onServerSwitch(ServerSwitchEvent event) {
		ProxiedPlayer player = event.getPlayer();
		FriendUtils myFriends = this.plugin.getFriendManager().getPlayer(player);

		String uniqueId = player.getUniqueId().toString();

		String server = player.getServer().getInfo().getName();
		if (this.plugin.getBoolean("Plugin.Enable-Status")
				&& this.plugin.getStringList("Plugin.Party-Warp.Game-Servers").stream().anyMatch(server::equalsIgnoreCase)
				&& this.plugin.getStatusManager().getStatus(player.getUniqueId()) != net.simplyrin.bungeefriends.utils.StatusManager.Status.ONLINE) {
			this.plugin.getStatusManager().setStatus(player.getUniqueId(), net.simplyrin.bungeefriends.utils.StatusManager.Status.ONLINE);
		}
		String previousServer = this.previousServer.get(uniqueId);

		if (previousServer == null) {
			this.previousServer.put(uniqueId, server);
			return;
		}

		if (!previousServer.equals(server) && !silentStatusSessions.contains(player.getUniqueId())) {
			for (String friends : myFriends.getFriends()) {
				if (this.plugin.getBoolean("Plugin.Enable-Server-Switch-Notifier")
						&& this.plugin.areFriendNotificationsEnabled(UUID.fromString(friends))) {
					MessageService targetMessages = this.plugin.getMessageService();

					String message = targetMessages.format("Friends.Server-Move",
						"displayName", myFriends.getDisplayNameFor(UUID.fromString(friends)), "server", server);

					this.plugin.infoFramed(UUID.fromString(friends), message, MessageFrame.MessageId.FRIEND_SERVER_MOVE);
				}
			}
		}

		this.previousServer.put(uniqueId, server);
	}

}
