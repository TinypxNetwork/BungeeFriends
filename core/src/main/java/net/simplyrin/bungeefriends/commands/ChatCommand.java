package net.simplyrin.bungeefriends.commands;

import java.util.Map;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import lombok.Getter;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.plugin.Command;
import net.simplyrin.bungeefriends.Main;
import net.simplyrin.bungeefriends.messages.MessageFrame;
import net.simplyrin.bungeefriends.messages.Messages;
import net.simplyrin.bungeefriends.messages.Permissions;
import net.simplyrin.bungeefriends.messages.MessageService;

/**
 * Created by SimplyRin on 2020/04/30.
 *
 * author: SimplyRin
 * license: LGPL v3
 * copyright: Copyright (c) 2021 SimplyRin
 */
public class ChatCommand extends Command {

	private Main plugin;
	@Getter
	private Map<UUID, String> channels = new ConcurrentHashMap<>();
	private final Map<UUID, GlobalMessage> globalMessages = new ConcurrentHashMap<>();

	private static final class GlobalMessage {
		final String text;
		final long expiresAt;
		GlobalMessage(String text, long expiresAt) { this.text = text; this.expiresAt = expiresAt; }
	}

	public void sendGlobal(ProxiedPlayer player, String message) {
		GlobalMessage marker = new GlobalMessage(message, System.currentTimeMillis() + 2000);
		globalMessages.put(player.getUniqueId(), marker);
		plugin.getProxy().getScheduler().schedule(plugin,
				() -> globalMessages.remove(player.getUniqueId(), marker), 2, TimeUnit.SECONDS);
		player.chat(message);
	}

	public boolean isGlobalMessage(UUID player, String text) {
		GlobalMessage marker = globalMessages.get(player);
		return marker != null && marker.expiresAt >= System.currentTimeMillis() && marker.text.equals(text);
	}

	public ChatCommand(Main plugin, String cmd) {
		super(cmd, null);
		this.plugin = plugin;
	}

	public static final String CHANNEL_ALL = "All";
	public static final String CHANNEL_PARTY = "Party";
	private static final String LEGACY_CHANNEL_ALL_CHAT = "AllChat";

	@Override
	public void execute(CommandSender sender, String[] args) {
		if (!(sender instanceof ProxiedPlayer)) {
			this.plugin.info(plugin.getMessageService().getString(Messages.INGAME_ONLY));
			return;
		}

		ProxiedPlayer player = (ProxiedPlayer) sender;
		MessageService messages = this.plugin.getMessageService();

		if (args.length > 0) {
			if (args[0].equalsIgnoreCase("all") || args[0].equalsIgnoreCase("a") || args[0].equalsIgnoreCase("default")) {
				this.channels.remove(player.getUniqueId());
				this.plugin.infoFrame(player, MessageFrame.MessageId.CHAT_UPDATED, MessageFrame.MessageId.CHAT_COMMAND_MESSAGES);
				this.plugin.info(player, messages.format("Chat.Update", "channel", messages.getString("Chat.Channels.All")));
				this.plugin.infoFrame(player, MessageFrame.MessageId.CHAT_UPDATED, MessageFrame.MessageId.CHAT_COMMAND_MESSAGES);
				return;
			}
			if (args[0].equalsIgnoreCase("party") || args[0].equalsIgnoreCase("p")) {
				if (this.plugin.getPartyManager() == null
						|| !this.plugin.getPartyManager().getPlayer(player).isJoinedParty()) {
					this.plugin.infoFramed(player, messages.getString("Chat.NeedInAParty"), MessageFrame.MessageId.CHAT_NEED_PARTY);
					return;
				}
				this.channels.put(player.getUniqueId(), CHANNEL_PARTY);
				this.plugin.infoFrame(player, MessageFrame.MessageId.CHAT_UPDATED, MessageFrame.MessageId.CHAT_COMMAND_MESSAGES);
				this.plugin.info(player, messages.format("Chat.Update", "channel", messages.getString("Chat.Channels.Party")));
				this.plugin.infoFrame(player, MessageFrame.MessageId.CHAT_UPDATED, MessageFrame.MessageId.CHAT_COMMAND_MESSAGES);
				return;
			}
			String configured = getConfiguredChannel(args[0]);
			if (configured != null) {
				if (!canUseChannel(player, configured)) {
					this.plugin.infoFramed(player, messages.getString("Chat.No-Permission"), MessageFrame.MessageId.CHAT_NO_PERMISSION);
					return;
				}
				this.channels.put(player.getUniqueId(), configured);
				this.plugin.infoFramed(player, messages.format("Chat.Update", "channel", getChannelDisplay(configured)), MessageFrame.MessageId.CHAT_UPDATED);
				return;
			}
			if (args[0].equalsIgnoreCase("staff") || args[0].equalsIgnoreCase("s")) {
				if (!player.hasPermission(Permissions.STAFF_CHAT) && !player.hasPermission(Permissions.ADMIN)) {
					this.plugin.infoFramed(player, messages.getString("Chat.No-Permission"), MessageFrame.MessageId.CHAT_NO_PERMISSION);
					return;
				}
				this.channels.put(player.getUniqueId(), "Staff");
				this.plugin.infoFrame(player, MessageFrame.MessageId.CHAT_UPDATED, MessageFrame.MessageId.CHAT_COMMAND_MESSAGES);
				this.plugin.info(player, messages.format("Chat.Update", "channel", messages.getString("Chat.Channels.Staff")));
				this.plugin.infoFrame(player, MessageFrame.MessageId.CHAT_UPDATED, MessageFrame.MessageId.CHAT_COMMAND_MESSAGES);
				return;
			}
			if (args[0].equalsIgnoreCase("admin")) {
				if (!player.hasPermission(Permissions.ADMIN)) {
					this.plugin.infoFramed(player, messages.getString("Chat.No-Permission"), MessageFrame.MessageId.CHAT_NO_PERMISSION);
					return;
				}
				this.channels.put(player.getUniqueId(), "Admin");
				this.plugin.infoFramed(player, messages.format("Chat.Update", "channel", messages.getString("Chat.Channels.Admin")),
						MessageFrame.MessageId.CHAT_UPDATED);
				return;
			}
		}

		this.plugin.infoFrame(player, MessageFrame.MessageId.CHAT_USAGE, MessageFrame.MessageId.CHAT_COMMAND_MESSAGES);
		this.plugin.info(player, messages.getString("Chat.Usage"));
		this.plugin.infoFrame(player, MessageFrame.MessageId.CHAT_USAGE, MessageFrame.MessageId.CHAT_COMMAND_MESSAGES);
	}

	public boolean canUseChannel(ProxiedPlayer player, String channel) {
		return player.hasPermission(Permissions.ADMIN) || player.hasPermission(getChannelPermission(channel));
	}

	public boolean canReceiveChannel(ProxiedPlayer player, String channel) {
		return player.hasPermission(getChannelPermission(channel));
	}

	public String getChannelPermission(String channel) {
		return "friends.chat." + channel.toLowerCase(Locale.ROOT);
	}

	public String getChannelDisplay(String channel) {
		String display = plugin.getMessageService().getString("Chat.Channels." + channel);
		return display == null || display.isEmpty() ? channel : display;
	}

	private String getConfiguredChannel(String input) {
		for (String key : plugin.getMessageService().getSectionKeys("Chat.Channels")) {
			if (key.equalsIgnoreCase(CHANNEL_ALL) || key.equalsIgnoreCase(CHANNEL_PARTY)
					|| key.equalsIgnoreCase("Staff") || key.equalsIgnoreCase("Admin")
					|| key.equalsIgnoreCase(LEGACY_CHANNEL_ALL_CHAT)) continue;
			if (key.equalsIgnoreCase(input)) return key;
		}
		return null;
	}

}
