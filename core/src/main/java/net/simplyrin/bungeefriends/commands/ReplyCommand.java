package net.simplyrin.bungeefriends.commands;

import java.util.UUID;
import java.util.Collections;

import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.plugin.Command;
import net.simplyrin.bungeefriends.Main;
import net.simplyrin.bungeefriends.messages.MessageFrame;
import net.simplyrin.bungeefriends.messages.Messages;
import net.simplyrin.bungeefriends.tools.ThreadPool;
import net.simplyrin.bungeefriends.utils.FriendManager.FriendUtils;
import net.simplyrin.bungeefriends.messages.MessageService;
import net.simplyrin.bungeefriends.utils.ReplyTargetUtils;
import net.simplyrin.bungeefriends.utils.MessageFormatter;
import net.simplyrin.bungeefriends.utils.MessageOrder;

/**
 * Created by SimplyRin on 2018/09/14.
 *
 * author: SimplyRin
 * license: LGPL v3
 * copyright: Copyright (c) 2021 SimplyRin
 */
public class ReplyCommand extends Command {

	private Main plugin;

	public ReplyCommand(Main plugin, String command) {
		super(command);
		this.plugin = plugin;
	}

	@Override
	public void execute(CommandSender sender, String[] args) {
		ThreadPool.run(() -> this.async(sender, args));
	}

	public void async(CommandSender sender, String[] args) {
		if (!(sender instanceof ProxiedPlayer)) {
			this.plugin.info(plugin.getMessageService().getString(Messages.INGAME_ONLY));
			return;
		}

		ProxiedPlayer player = (ProxiedPlayer) sender;
		FriendUtils myFriends = this.plugin.getFriendManager().getPlayer(player);
		MessageService messages = this.plugin.getMessageService();

		UUID targetUniqueId = this.plugin.getReplyTargetMap().get(myFriends.getUniqueId());
		if (targetUniqueId == null) {
			this.plugin.infoFramed(player, messages.format("Reply-Command.Target", "targetDisplayName", "&cNone!"),
					MessageFrame.MessageId.REPLY_TARGET_NONE);
			return;
		}

		if (args.length > 0) {
			if (this.plugin.getBoolean("Plugin.Enable-Status") && this.plugin.getStatusManager().getStatus(player.getUniqueId())
					== net.simplyrin.bungeefriends.utils.StatusManager.Status.APPEAR_OFFLINE) {
				this.plugin.infoFramed(player, messages.getString("Tell-Command.AppearOffline-CantSend"), MessageFrame.MessageId.TELL_APPEAR_OFFLINE);
				return;
			}
			FriendUtils targetFriends = this.plugin.getFriendManager().getPlayer(targetUniqueId);
			MessageService targetMessages = this.plugin.getMessageService();

			if (targetFriends.getPlayer() == null || (this.plugin.getBoolean("Plugin.Enable-Status")
					&& this.plugin.getStatusManager().getStatus(targetUniqueId) == net.simplyrin.bungeefriends.utils.StatusManager.Status.APPEAR_OFFLINE)) {
				this.plugin.infoFramed(player, messages.format("Tell-Command.Offline", "targetDisplayName", targetFriends.getDisplayNameFor(player.getUniqueId())),
						MessageFrame.MessageId.TELL_OFFLINE);
				return;
			}

			String message = "";
			for (int i = 0; i < args.length; i++) {
				message = message + args[i] + " ";
			}

			this.plugin.info(player, messages.format("Tell-Command.YourSelf", "targetDisplayName", targetFriends.getDisplayNameFor(player.getUniqueId()), "message", message));
			this.plugin.info(targetFriends.getPlayer(), targetMessages.format("Tell-Command.Target", "displayName", myFriends.getDisplayNameFor(targetFriends.getUniqueId()), "message", message));

			ReplyTargetUtils.recordConversation(this.plugin.getReplyTargetMap(), player.getUniqueId(), targetFriends.getUniqueId());
			return;
		}

		FriendUtils targetFriends = this.plugin.getFriendManager().getPlayer(targetUniqueId);
		MessageOrder.sendPlayer(this.plugin, player, messages, "Reply-Usage", MessageFrame.MessageId.REPLY_USAGE,
				MessageFormatter.values("targetDisplayName", targetFriends.getDisplayNameFor(player.getUniqueId())), null, Collections.emptySet());
	}

}
