package net.simplyrin.bungeefriends.commands;

import java.util.Collections;
import java.util.UUID;

import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.plugin.Command;
import net.simplyrin.bungeefriends.Main;
import net.simplyrin.bungeefriends.messages.MessageFrame;
import net.simplyrin.bungeefriends.messages.Messages;
import net.simplyrin.bungeefriends.tools.ThreadPool;
import net.simplyrin.bungeefriends.utils.MessageOrder;
import net.simplyrin.bungeefriends.utils.FriendManager.FriendUtils;
import net.simplyrin.bungeefriends.messages.MessageService;

/**
 * Created by SimplyRin on 2021/02/12.
 *
 * author: SimplyRin
 * license: LGPL v3
 * copyright: Copyright (c) 2021 SimplyRin
 */
public class FriendConsoleCommand extends Command {

	private Main plugin;

	public FriendConsoleCommand(Main plugin, String cmd) {
		super(cmd, null);
		this.plugin = plugin;
	}

	@Override
	public void execute(CommandSender sender, String[] args) {
		ThreadPool.run(() -> this.async(sender, args));
	}

	public void async(CommandSender sender, String[] args) {
		if (sender instanceof ProxiedPlayer) {
			this.plugin.info(plugin.getMessageService().getString(Messages.CONSOLE_ONLY));
			return;
		}

		MessageService messages = this.plugin.getMessageService();

		if (args.length > 0) {
			if (args[0].equalsIgnoreCase("prefix")) {
				if (args.length > 1) {
					UUID target = this.plugin.getPlayerManager().getPlayerUniqueId(args[1]);
					if (target == null) {
						this.plugin.infoFramedConsole(messages.format("Cant-Find", "name", args[1]), MessageFrame.MessageId.PLAYER_NOT_FOUND);
						return;
					}
					if (args.length > 2) {
						FriendUtils targetFriends = this.plugin.getFriendManager().getPlayer(target);
						String prefix = "";
						for (int i = 2; i < args.length; i++) {
							prefix = prefix + args[i] + " ";
						}
						int maxLength = this.plugin.getConfigManager().getConfig().getInt("Plugin.Friend.Max-Prefix-Length", 16);
						if (prefix.trim().length() > maxLength) {
							this.plugin.infoFramedConsole(messages.format("Console-Prefix.TooLong", "maxLength", maxLength), MessageFrame.MessageId.CONSOLE_PREFIX_TOO_LONG);
							return;
						}

						if (prefix.trim().length() <= 2) {
							prefix = prefix.trim();
						}
						String displayName = targetFriends.getDisplayName();
						targetFriends.setPrefix(prefix);

						this.plugin.infoFramedConsole(messages.format("Console-Prefix.To", "targetDisplayName", displayName,
								"prefix", ChatColor.translateAlternateColorCodes('&', prefix.trim())), MessageFrame.MessageId.CONSOLE_PREFIX_SET);
						return;
					}
				}
				this.plugin.infoFramedConsole(messages.getString("Console-Prefix.Usage"), MessageFrame.MessageId.CONSOLE_PREFIX);
				return;
			}

			if (args[0].equalsIgnoreCase("reload")) {
				if (args.length > 1) {
					if (args[1].equalsIgnoreCase("all")) {
						this.plugin.getConfigManager().reload();
						this.plugin.infoFramedConsole(messages.getString("Reload.Config"), MessageFrame.MessageId.CONSOLE_RELOAD_CONFIG);

						boolean messagesReloaded = this.plugin.getMessageService().reload();
						this.plugin.infoFramedConsole(messages.getString(messagesReloaded ? "Reload.Messages" : "Reload.Messages-Failed"), MessageFrame.MessageId.CONSOLE_RELOAD_MESSAGES);
						return;
					}
					if (args[1].equalsIgnoreCase("config")) {
						this.plugin.getConfigManager().reload();
						this.plugin.infoFramedConsole(messages.getString("Reload.Config"), MessageFrame.MessageId.CONSOLE_RELOAD_CONFIG);
						return;
					}
				}

				this.plugin.infoFramedConsole(messages.getString("Reload.Usage"), MessageFrame.MessageId.CONSOLE_RELOAD_USAGE);
				return;
			}

		}

		MessageOrder.sendConsole(this.plugin, messages, "Console-Help", MessageFrame.MessageId.CONSOLE_HELP,
				Collections.singletonMap("Help.Prefix", messages.getString("Help.Console-Prefix")),
				line -> line.replace("/friend", "/friendconsole"));
		return;
	}

}
