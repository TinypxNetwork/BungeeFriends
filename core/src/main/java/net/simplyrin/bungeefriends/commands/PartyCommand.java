package net.simplyrin.bungeefriends.commands;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.plugin.Command;
import net.md_5.bungee.api.plugin.TabExecutor;
import net.simplyrin.bungeefriends.Main;
import net.simplyrin.bungeefriends.exceptions.parties.NotInvitedException;
import net.simplyrin.bungeefriends.exceptions.parties.NotJoinedException;
import net.simplyrin.bungeefriends.messages.MessageFrame;
import net.simplyrin.bungeefriends.messages.Messages;
import net.simplyrin.bungeefriends.messages.Permissions;
import net.simplyrin.bungeefriends.tools.ThreadPool;
import net.simplyrin.bungeefriends.utils.LanguageManager.LanguageUtils;
import net.simplyrin.bungeefriends.utils.MessageBuilder;
import net.simplyrin.bungeefriends.utils.PartyManager.PartyUtils;

/**
 * Created by SimplyRin on 2018/07/31.
 *
 * author: SimplyRin
 * license: LGPL v3
 * copyright: Copyright (c) 2021 SimplyRin
 */
public class PartyCommand extends Command implements TabExecutor {

	private Main plugin;

	public PartyCommand(Main plugin) {
		super("party", null, "p");
		this.plugin = plugin;
	}

	private void frame(ProxiedPlayer player, MessageFrame.MessageId id) {
		this.plugin.infoFrame(player, id, MessageFrame.MessageId.PARTY_BROADCAST);
	}

	private void frame(UUID player, MessageFrame.MessageId id) {
		this.plugin.infoFrame(player, id, MessageFrame.MessageId.PARTY_BROADCAST);
	}

	@Override
	public Iterable<String> onTabComplete(CommandSender sender, String[] args) {
		List<String> matches = new ArrayList<>();
		if (!plugin.getBoolean("Plugin.Enable-Tab-Complete") || args == null || args.length == 0) return matches;
		String input = args[args.length - 1] == null ? "" : args[args.length - 1].toLowerCase(java.util.Locale.ROOT);
		if (args.length == 1) {
			for (String command : new String[] {"invite", "leave", "list", "remove", "kick", "promote", "demote", "transfer", "disband", "accept", "hijack", "setting", "warp", "toggle", "chat", "kickoffline", "help"})
				if (command.startsWith(input) && (!command.equals("hijack") || sender.hasPermission(Permissions.ADMIN) || sender.hasPermission(Permissions.PARTY_HIJACK))) matches.add(command);
			if (!matches.isEmpty() || input.isEmpty()) return matches;
			return playerMatches(sender, input);
		}
		String command = args[0].toLowerCase(java.util.Locale.ROOT);
		if (command.equals("setting") && args.length == 2) {
			for (String option : new String[] {"allinvite", "mute", "private", "help"})
				if (option.startsWith(input) && (!option.equals("private") || sender.hasPermission(Permissions.ADMIN) || sender.hasPermission(Permissions.PARTY_PRIVATE))) matches.add(option);
		} else if (args.length == 2 && (command.equals("invite") || command.equals("remove") || command.equals("kick")
				|| command.equals("promote") || command.equals("demote") || command.equals("transfer") || command.equals("accept") || command.equals("hijack"))) {
			if (command.equals("hijack") && !sender.hasPermission(Permissions.ADMIN) && !sender.hasPermission(Permissions.PARTY_HIJACK)) return matches;
			return playerMatches(sender, input);
		}
		return matches;
	}

	private List<String> playerMatches(CommandSender sender, String input) {
		List<String> matches = new ArrayList<>();
		if (!(sender instanceof ProxiedPlayer) || input.isEmpty() || ((ProxiedPlayer) sender).getServer() == null) return matches;
		String server = ((ProxiedPlayer) sender).getServer().getInfo().getName();
		for (ProxiedPlayer player : plugin.getProxy().getPlayers())
			if (player.getServer() != null && player.getServer().getInfo().getName().equals(server)
					&& player.getName().toLowerCase(java.util.Locale.ROOT).startsWith(input)) matches.add(player.getName());
		return matches;
	}

	@Override
	public void execute(CommandSender sender, String[] args) {
		ThreadPool.run(() -> this.async(sender, args));
	}

	public void async(CommandSender sender, String[] args) {
		if (!(sender instanceof ProxiedPlayer)) {
			this.plugin.info(Messages.INGAME_ONLY);
			return;
		}

		ProxiedPlayer player = (ProxiedPlayer) sender;
		PartyUtils myParties = this.plugin.getPartyManager().getPlayer(player);
		LanguageUtils langUtils = this.plugin.getLanguageManager().getPlayer(player);

		if (args.length > 0) {
			if (args[0].equalsIgnoreCase("invite")) {
				if (args.length > 1) {
					this.invite(player, myParties, args[1]);
					return;
				}
				this.plugin.infoFramed(player, langUtils.getString("Invite.Usage"), MessageFrame.MessageId.PARTY_INVITE_USAGE);
				return;
			}

			if (args[0].equalsIgnoreCase("leave")) {
				try {
					if (myParties.isPartyOwner()) {
						this.plugin.infoFramed(player, langUtils.getString("Leave.NeedDisband"), MessageFrame.MessageId.PARTY_LEAVE_NEED_DISBAND);
						return;
					}
				} catch (Exception e) {
				}

				if (!myParties.isJoinedParty()) {
					this.plugin.infoFramed(player, langUtils.getString("No-Joined-The-Party"), MessageFrame.MessageId.NO_JOINED_PARTY);
					return;
				}

				PartyUtils partyLeader = myParties.leaveCurrentParty();
				LanguageUtils partyLeaderLangUtils = this.plugin.getLanguageManager().getPlayer(partyLeader.getUniqueId());

				this.plugin.infoFramed(player, langUtils.getString("Leave.You-Left"), MessageFrame.MessageId.PARTY_LEFT);

				if (myParties.getParties().size() > 0) {
					this.plugin.infoFramed(partyLeader.getPlayer(), partyLeaderLangUtils.format("Leave.Player-Left", "displayName", myParties.getDisplayName()),
							MessageFrame.MessageId.PARTY_PLAYER_LEFT);

					for (String partyPlayerUniqueId : myParties.getParties()) {
						ProxiedPlayer partyPlayer = this.plugin.getProxy().getPlayer(partyPlayerUniqueId);
						LanguageUtils partyPlayerLangUtils = this.plugin.getLanguageManager().getPlayer(partyPlayerUniqueId);
						this.plugin.infoFramed(partyPlayer, partyPlayerLangUtils.format("Leave.Player-Left", "displayName", myParties.getDisplayName()),
								MessageFrame.MessageId.PARTY_PLAYER_LEFT);
					}
				}
				return;
			}

			if (args[0].equalsIgnoreCase("list")) {
				if (!myParties.isJoinedParty()) {
					this.plugin.infoFramed(player, langUtils.getString("No-Joined-The-Party"), MessageFrame.MessageId.NO_JOINED_PARTY);
					return;
				}

				PartyUtils partyLeader;
				try {
					partyLeader = myParties.getPartyLeader();
				} catch (NotJoinedException e) {
					return;
				}

				List<String> parties = partyLeader.getParties();

				List<String> moderators = partyLeader.getModerators();
				StringBuilder moderatorText = new StringBuilder();
				StringBuilder members = new StringBuilder();
				for (String partyPlayerUniqueId : parties) {
					PartyUtils member = this.plugin.getPartyManager().getPlayer(partyPlayerUniqueId);
					StringBuilder target = moderators.contains(partyPlayerUniqueId) ? moderatorText : members;
					if (target.length() > 0) target.append("&7, ");
					target.append(member.getDisplayName()).append(member.getPlayer() != null ? " &a●" : " &c●");
				}

				this.plugin.infoFrame(player, MessageFrame.MessageId.PARTY_LIST);
				this.plugin.info(player, langUtils.format("List.Party-Header", "size", String.valueOf(parties.size() + 1)));
				this.plugin.info(player, langUtils.format("List.Party-Leader", "leader", partyLeader.getDisplayName() + (partyLeader.getPlayer() != null ? " &a●" : " &c●")));
				if (moderatorText.length() > 0)
					this.plugin.info(player, langUtils.format("List.Party-Moderators", "moderators", moderatorText.toString()));
				if (members.length() > 0)
					this.plugin.info(player, langUtils.format("List.Party-Members", "members", members.toString()));
				this.plugin.infoFrame(player, MessageFrame.MessageId.PARTY_LIST);
				return;
			}

			if (args[0].equalsIgnoreCase("remove") || args[0].equalsIgnoreCase("kick")) {
				if (args.length > 1) {
					if (!myParties.isJoinedParty()) {
						this.plugin.infoFramed(player, langUtils.getString("No-Joined-The-Party"), MessageFrame.MessageId.NO_JOINED_PARTY);
						return;
					}
					try {
						if (!myParties.isPartyOwner()) {
							this.plugin.infoFramed(player, langUtils.getString("Disband.Must-Leader"), MessageFrame.MessageId.PARTY_MUST_LEADER);
							return;
						}
					} catch (NotJoinedException e) {
						this.plugin.infoFramed(player, langUtils.formatException(e, "Exceptions.Not-Joined"), MessageFrame.MessageId.NO_JOINED_PARTY);
						return;
					}

					UUID target = this.plugin.getPlayerManager().getPlayerUniqueId(args[1]);
					if (target == null) {
						this.frame(player, MessageFrame.MessageId.PLAYER_NOT_FOUND);
						this.plugin.info(player, langUtils.format("Cant-Find", "name", args[1]));
						this.frame(player, MessageFrame.MessageId.PLAYER_NOT_FOUND);
						return;
					}
					PartyUtils targetParties = this.plugin.getPartyManager().getPlayer(target);

					try {
						myParties.remove(target);
					} catch (NotJoinedException e) {
						this.frame(player, MessageFrame.MessageId.PARTY_MEMBER_NOT_FOUND);
						this.plugin.info(player, langUtils.formatException(e, "Exceptions.Isnt-In-Your-Party", "targetDisplayName", targetParties.getDisplayName()));
						this.frame(player, MessageFrame.MessageId.PARTY_MEMBER_NOT_FOUND);
						return;
					}

					this.frame(player, MessageFrame.MessageId.PARTY_MEMBER_REMOVED);
					this.plugin.info(player, langUtils.format("Remove-Party.Member-Removed", "targetDisplayName", targetParties.getDisplayName()));
					this.frame(player, MessageFrame.MessageId.PARTY_MEMBER_REMOVED);

					if (myParties.getParties().size() > 0) {
						for (String partyPlayerUniqueId : myParties.getParties()) {
							ProxiedPlayer partyPlayer = this.plugin.getProxy().getPlayer(partyPlayerUniqueId);
							LanguageUtils targetLangUtils = this.plugin.getLanguageManager().getPlayer(partyPlayerUniqueId);

							this.frame(partyPlayer, MessageFrame.MessageId.PARTY_MEMBER_REMOVED);
							this.plugin.info(partyPlayer, targetLangUtils.format("Remove-Party.Member-Removed", "targetDisplayName", targetParties.getDisplayName()));
							this.frame(partyPlayer, MessageFrame.MessageId.PARTY_MEMBER_REMOVED);
						}
					}

					LanguageUtils targetLangUtils = this.plugin.getLanguageManager().getPlayer(target);

					this.frame(target, MessageFrame.MessageId.PARTY_REMOVE_ME);
					this.plugin.info(target, targetLangUtils.format("Remove-Party.Me-Removed", "displayName", myParties.getDisplayName()));
					this.frame(target, MessageFrame.MessageId.PARTY_REMOVE_ME);
					return;
				}
				this.frame(player, MessageFrame.MessageId.PARTY_REMOVE_USAGE);
				this.plugin.info(player, langUtils.getString("Remove-Party.Usage"));
				this.frame(player, MessageFrame.MessageId.PARTY_REMOVE_USAGE);
				return;
			}

			if (args[0].equalsIgnoreCase("promote")) {
				try {
					if (!myParties.isPartyOwner()) {
						this.frame(player, MessageFrame.MessageId.PARTY_MUST_LEADER);
						this.plugin.info(player, langUtils.getString("Disband.Must-Leader"));
						this.frame(player, MessageFrame.MessageId.PARTY_MUST_LEADER);
						return;
					}
				} catch (NotJoinedException e) {
					this.frame(player, MessageFrame.MessageId.NO_JOINED_PARTY);
					this.plugin.info(player, langUtils.formatException(e, "Exceptions.Not-Joined"));
					this.frame(player, MessageFrame.MessageId.NO_JOINED_PARTY);
					return;
				}

				if (args.length > 1) {
					UUID target = this.plugin.getPlayerManager().getPlayerUniqueId(args[1]);
					if (target == null) {
						this.frame(player, MessageFrame.MessageId.PLAYER_NOT_FOUND);
						this.plugin.info(player, langUtils.format("Cant-Find", "name", args[1]));
						this.frame(player, MessageFrame.MessageId.PLAYER_NOT_FOUND);
						return;
					}
					PartyUtils newPartyLeader = this.plugin.getPartyManager().getPlayer(target);
					UUID uniqueId = newPartyLeader.getUniqueId();

					try {
						myParties.promote(uniqueId);
					} catch (NotJoinedException e) {
						this.frame(player, MessageFrame.MessageId.PARTY_MEMBER_NOT_FOUND);
						this.plugin.info(player, langUtils.formatException(e, "Exceptions.Isnt-In-Your-Party", "targetDisplayName", newPartyLeader.getDisplayName()));
						this.frame(player, MessageFrame.MessageId.PARTY_MEMBER_NOT_FOUND);
						return;
					}

					for (String partyPlayerUniqueId : myParties.getParties()) {
						PartyUtils targetPlayer = this.plugin.getPartyManager().getPlayer(partyPlayerUniqueId);
						LanguageUtils targetLangUtils = this.plugin.getLanguageManager().getPlayer(partyPlayerUniqueId);

						this.frame(targetPlayer.getPlayer(), MessageFrame.MessageId.PARTY_PROMOTED);
						this.plugin.info(targetPlayer.getPlayer(), targetLangUtils.format("Promote.Promoted", "displayName", myParties.getDisplayName(), "targetDisplayName", newPartyLeader.getDisplayName()));
						this.frame(targetPlayer.getPlayer(), MessageFrame.MessageId.PARTY_PROMOTED);
					}
					this.plugin.infoFramed(player, langUtils.format("Promote.Promoted", "displayName", myParties.getDisplayName(), "targetDisplayName", newPartyLeader.getDisplayName()), MessageFrame.MessageId.PARTY_PROMOTED);

					return;
				}

				this.frame(player, MessageFrame.MessageId.PARTY_PROMOTE_USAGE);
				this.plugin.info(player, langUtils.getString("Promote.Usage"));
				this.frame(player, MessageFrame.MessageId.PARTY_PROMOTE_USAGE);
				return;
			}

			if (args[0].equalsIgnoreCase("demote") || args[0].equalsIgnoreCase("transfer")) {
				boolean transfer = args[0].equalsIgnoreCase("transfer");
				if (args.length <= 1) {
					this.plugin.infoFramed(player, langUtils.getString(transfer ? "Transfer.Usage" : "Demote.Usage"),
							transfer ? MessageFrame.MessageId.PARTY_TRANSFER_USAGE : MessageFrame.MessageId.PARTY_DEMOTE_USAGE);
					return;
				}
				try {
				if (!myParties.isPartyOwner()) { this.plugin.infoFramed(player, langUtils.getString("Disband.Must-Leader"), MessageFrame.MessageId.PARTY_MUST_LEADER); return; }
			} catch (NotJoinedException e) { this.plugin.infoFramed(player, langUtils.formatException(e, "Exceptions.Not-Joined"), MessageFrame.MessageId.NO_JOINED_PARTY); return; }
				UUID target = this.plugin.getPlayerManager().getPlayerUniqueId(args[1]);
			if (target == null) { this.plugin.infoFramed(player, langUtils.format("Cant-Find", "name", args[1]), MessageFrame.MessageId.PLAYER_NOT_FOUND); return; }
				PartyUtils targetParty = this.plugin.getPartyManager().getPlayer(target);
				try {
					if (transfer) myParties.transferLeadership(target);
					else myParties.demote(target);
				} catch (NotJoinedException e) {
				this.plugin.infoFramed(player, langUtils.formatException(e, "Exceptions.Isnt-In-Your-Party", "targetDisplayName", targetParty.getDisplayName()), MessageFrame.MessageId.PARTY_MEMBER_NOT_FOUND);
					return;
				}
				String messageKey = transfer ? "Transfer.Transferred" : "Demote.Demoted";
			MessageFrame.MessageId messageId = transfer ? MessageFrame.MessageId.PARTY_TRANSFERRED : MessageFrame.MessageId.PARTY_DEMOTED;
				for (String id : myParties.getParties()) {
					LanguageUtils targetLanguage = this.plugin.getLanguageManager().getPlayer(id);
				this.plugin.infoFramed(UUID.fromString(id), targetLanguage.format(messageKey, "displayName", myParties.getDisplayName(), "targetDisplayName", targetParty.getDisplayName()), messageId);
				}
				if (transfer) {
				this.plugin.infoFramed(target, this.plugin.getLanguageManager().getPlayer(target).format(messageKey,
						"displayName", myParties.getDisplayName(), "targetDisplayName", targetParty.getDisplayName()), messageId);
				}
			this.plugin.infoFramed(player, langUtils.format(messageKey, "displayName", myParties.getDisplayName(), "targetDisplayName", targetParty.getDisplayName()), messageId);
				return;
			}

			if (args[0].equalsIgnoreCase("hijack")) {
				if (!player.hasPermission(Permissions.ADMIN) && !player.hasPermission(Permissions.PARTY_HIJACK)) {
					this.plugin.infoFramed(player, langUtils.getString(Messages.NO_PERMISSION), MessageFrame.MessageId.NO_PERMISSION);
					return;
				}

				if (args.length > 1) {
					UUID target = this.plugin.getPlayerManager().getPlayerUniqueId(args[1]);
					if (target == null) {
						this.frame(player, MessageFrame.MessageId.PLAYER_NOT_FOUND);
						this.plugin.info(player, langUtils.format("Cant-Find", "name", args[1]));
						this.frame(player, MessageFrame.MessageId.PLAYER_NOT_FOUND);
						return;
					}

					PartyUtils targetParty = this.plugin.getPartyManager().getPlayer(target);
					try {
						if (!targetParty.isPartyOwner()) {
							targetParty = targetParty.getPartyLeader();
						}
					} catch (Exception e) {
					}

					if (targetParty.getParties().size() == 0) {
						this.frame(player, MessageFrame.MessageId.PARTY_HIJACK_NOT_JOINED);
						this.plugin.info(player, langUtils.getString("Hijack.PlayerNotJoined"));
						this.frame(player, MessageFrame.MessageId.PARTY_HIJACK_NOT_JOINED);
						return;
					}

					try {
						targetParty.hijack(player);
					} catch (IllegalStateException e) {
					this.plugin.infoFramed(player, langUtils.getString("Hijack.Failed"), MessageFrame.MessageId.PARTY_HIJACK_FAILED);
						return;
					}

					for (String partyPlayerUniqueId : targetParty.getParties()) {
						PartyUtils targetPlayer = this.plugin.getPartyManager().getPlayer(partyPlayerUniqueId);
						LanguageUtils targetLangUtils = this.plugin.getLanguageManager().getPlayer(partyPlayerUniqueId);

						this.frame(targetPlayer.getPlayer(), MessageFrame.MessageId.PARTY_HIJACK_OTHER);
						this.plugin.info(targetPlayer.getPlayer(), targetLangUtils.format("Hijack.Other", "displayName", myParties.getDisplayName()));
						this.frame(targetPlayer.getPlayer(), MessageFrame.MessageId.PARTY_HIJACK_OTHER);
					}

					this.frame(myParties.getPlayer(), MessageFrame.MessageId.PARTY_HIJACK_YOU);
					this.plugin.info(myParties.getPlayer(), langUtils.getString("Hijack.You"));
					this.frame(myParties.getPlayer(), MessageFrame.MessageId.PARTY_HIJACK_YOU);

					return;
				}

				this.frame(player, MessageFrame.MessageId.PARTY_HIJACK_USAGE);
				this.plugin.info(player, langUtils.getString("Hijack.Usage"));
				this.frame(player, MessageFrame.MessageId.PARTY_HIJACK_USAGE);
				return;
			}

			if (args[0].equalsIgnoreCase("warp")) {
				if (!this.plugin.getBoolean("Plugin.Enable-Party-Warp")) {
					this.plugin.infoFramed(player, langUtils.getString("Warp.Disabled"), MessageFrame.MessageId.PARTY_WARP_DISABLED);
					return;
				}
				try {
					if (!myParties.isPartyOwner()) {
						this.frame(player, MessageFrame.MessageId.PARTY_MUST_LEADER);
						this.plugin.info(player, langUtils.getString("Disband.Must-Leader"));
						this.frame(player, MessageFrame.MessageId.PARTY_MUST_LEADER);
						return;
					}
				} catch (NotJoinedException e) {
					this.frame(player, MessageFrame.MessageId.NO_JOINED_PARTY);
					this.plugin.info(player, langUtils.getString("No-Joined-The-Party"));
					this.frame(player, MessageFrame.MessageId.NO_JOINED_PARTY);
					return;
				}
				if (player.getServer() == null || player.getServer().getInfo() == null) {
					this.plugin.infoFramed(player, langUtils.getString("Warp.No-Server"), MessageFrame.MessageId.PARTY_WARP_NO_SERVER);
					return;
				}
				String destination = player.getServer().getInfo().getName();
				if (destination == null || destination.isEmpty()) {
					this.plugin.infoFramed(player, langUtils.getString("Warp.No-Server"), MessageFrame.MessageId.PARTY_WARP_NO_SERVER);
					return;
				}
				if (this.plugin.isPartyWarpBlocked(destination)) {
					this.plugin.infoFramed(player, langUtils.getString("Warp.Blocked"), MessageFrame.MessageId.PARTY_WARP_BLOCKED);
					return;
				}
				if (!this.plugin.getPartyWarpManager().confirmOrPrompt(player, myParties, langUtils)) return;

				this.frame(player, MessageFrame.MessageId.WARP_SUMMON);
				this.plugin.info(player, langUtils.format("Warp.Summon", "displayName", myParties.getDisplayName()));
				this.frame(player, MessageFrame.MessageId.WARP_SUMMON);

				this.plugin.getPartyWarpManager().startWarp(player, myParties, true);
				return;
			}

			if (args[0].equalsIgnoreCase("accept")) {
				if (args.length > 1) {
					UUID target = this.plugin.getPlayerManager().getPlayerUniqueId(args[1]);
					if (target == null) {
						this.frame(player, MessageFrame.MessageId.PLAYER_NOT_FOUND);
						this.plugin.info(player, langUtils.format("Cant-Find", "name", args[1]));
						this.frame(player, MessageFrame.MessageId.PLAYER_NOT_FOUND);
						return;
					}
					PartyUtils targetParties = this.plugin.getPartyManager().getPlayer(target);
					try {
						targetParties.acceptRequest(player.getUniqueId());
					} catch (Exception e) {
						this.plugin.infoFramed(player, langUtils.formatException(e, "Exceptions.Havent-Received-Invite"), MessageFrame.MessageId.PARTY_INVITE_ERROR);
						return;
					}

					this.frame(player, MessageFrame.MessageId.PARTY_ACCEPTED);
					this.plugin.info(player, langUtils.format("Accept-Party.You-Joined", "targetDisplayName", targetParties.getDisplayName()));
					this.frame(player, MessageFrame.MessageId.PARTY_ACCEPTED);

					LanguageUtils targetLangUtils = this.plugin.getLanguageManager().getPlayer(targetParties.getUniqueId());

					this.frame(targetParties.getPlayer(), MessageFrame.MessageId.PARTY_JOINED);
					this.plugin.info(targetParties.getPlayer(), targetLangUtils.format("Accept-Party.Joined", "displayName", myParties.getDisplayName()));
					this.frame(targetParties.getPlayer(), MessageFrame.MessageId.PARTY_JOINED);

					for (String partyPlayerUniqueId : targetParties.getParties()) {
						PartyUtils targetPlayer = this.plugin.getPartyManager().getPlayer(partyPlayerUniqueId);
						targetLangUtils = this.plugin.getLanguageManager().getPlayer(targetPlayer.getUniqueId());

						this.frame(targetPlayer.getPlayer(), MessageFrame.MessageId.PARTY_JOINED);
						this.plugin.info(targetPlayer.getPlayer(), targetLangUtils.format("Accept-Party.Joined", "displayName", myParties.getDisplayName()));
						this.frame(targetPlayer.getPlayer(), MessageFrame.MessageId.PARTY_JOINED);
					}

					return;
				}
				this.frame(player, MessageFrame.MessageId.PARTY_ACCEPT_USAGE);
				this.plugin.info(player, langUtils.getString("Accept-Party.Usage"));
				this.frame(player, MessageFrame.MessageId.PARTY_ACCEPT_USAGE);
				return;
			}

			if (args[0].equalsIgnoreCase("setting")) {
				if (args.length == 1 || args[1].equalsIgnoreCase("help")) {
					this.plugin.infoFrame(player, MessageFrame.MessageId.PARTY_SETTING_HELP);
					for (String key : new String[] {"Command", "AllInvite", "Mute", "Private"})
						this.plugin.info(player, langUtils.getString("Help-Party-Setting." + key));
					this.plugin.infoFrame(player, MessageFrame.MessageId.PARTY_SETTING_HELP);
					return;
				}
				if (args.length != 2 || !(args[1].equalsIgnoreCase("allinvite")
						|| args[1].equalsIgnoreCase("mute") || args[1].equalsIgnoreCase("private"))) {
					this.plugin.infoFramed(player, langUtils.getString("Party-Setting.Usage"), MessageFrame.MessageId.PARTY_SETTING_USAGE);
					return;
				}
				boolean moderatorMute = args[1].equalsIgnoreCase("mute") && myParties.isJoinedParty();
				PartyUtils settingsParty;
				try {
					settingsParty = myParties.isPartyOwner() ? myParties : myParties.getPartyLeader();
					if (!myParties.isPartyOwner() && !moderatorMute) {
						this.plugin.infoFramed(player, langUtils.getString("Disband.Must-Leader"), MessageFrame.MessageId.PARTY_MUST_LEADER);
						return;
					}
					if (moderatorMute && !settingsParty.isPartyModerator(player.getUniqueId())) {
						this.plugin.infoFramed(player, langUtils.getString("Disband.Must-Leader"), MessageFrame.MessageId.PARTY_MUST_LEADER);
						return;
					}
				} catch (NotJoinedException e) {
					this.plugin.infoFramed(player, langUtils.formatException(e, "Exceptions.Not-Joined"), MessageFrame.MessageId.NO_JOINED_PARTY);
					return;
				}
				if (args[1].equalsIgnoreCase("private") && !player.hasPermission(Permissions.PARTY_PRIVATE)
						&& !player.hasPermission(Permissions.ADMIN)) {
					this.plugin.infoFramed(player, langUtils.getString("Party-Private.No-Permission"), MessageFrame.MessageId.PARTY_PRIVATE_NO_PERMISSION);
					return;
				}
				String field = args[1].equalsIgnoreCase("allinvite") ? "AllInvite"
						: args[1].equalsIgnoreCase("mute") ? "Mute" : "Private";
				String key = "Parties." + settingsParty.getUniqueId() + "." + field;
				boolean enabled = !this.plugin.getBoolean(key);
				this.plugin.set(key, enabled);
				if (!this.plugin.isEnabledMySQL()) this.plugin.getDataManager().save();
				MessageFrame.MessageId settingId = field.equals("AllInvite")
						? (enabled ? MessageFrame.MessageId.PARTY_SETTING_ALL_INVITE_ENABLED : MessageFrame.MessageId.PARTY_SETTING_ALL_INVITE_DISABLED)
						: field.equals("Mute")
						? (enabled ? MessageFrame.MessageId.PARTY_SETTING_MUTE_ENABLED : MessageFrame.MessageId.PARTY_SETTING_MUTE_DISABLED)
						: (enabled ? MessageFrame.MessageId.PARTY_SETTING_PRIVATE_ENABLED : MessageFrame.MessageId.PARTY_SETTING_PRIVATE_DISABLED);
				settingsParty.broadcast(langUtils.format("Party-" + field + "." + (enabled ? "Enabled" : "Disabled"),
					"displayName", settingsParty.getDisplayName()), settingId);
				if (field.equals("Mute") && enabled)
					settingsParty.broadcast(langUtils.getString("Party-Mute.Restricted-Chat-Info"), MessageFrame.MessageId.PARTY_SETTING_MUTE_INFO);
				return;
			}

			if (args[0].equalsIgnoreCase("toggle")) {
				boolean bool = myParties.isEnabledReceiveRequest();
				if (bool) {
					myParties.setEnabledReceiveRequest(false);
					this.frame(player, MessageFrame.MessageId.PARTY_TOGGLE_DISABLED);
					this.plugin.info(player, langUtils.getString("Toggle-Party.Disabled"));
					this.frame(player, MessageFrame.MessageId.PARTY_TOGGLE_DISABLED);
					return;
				}
				myParties.setEnabledReceiveRequest(true);
				this.frame(player, MessageFrame.MessageId.PARTY_TOGGLE_ENABLED);
				this.plugin.info(player, langUtils.getString("Toggle-Party.Enabled"));
				this.frame(player, MessageFrame.MessageId.PARTY_TOGGLE_ENABLED);
				return;
			}

			if (args[0].equalsIgnoreCase("disband")) {
				try {
					if (!myParties.isPartyOwner()) {
						this.frame(player, MessageFrame.MessageId.PARTY_MUST_LEADER);
						this.plugin.info(player, langUtils.getString("Disband.Must-Leader"));
						this.frame(player, MessageFrame.MessageId.PARTY_MUST_LEADER);
						return;
					}
				} catch (NotJoinedException e) {
					this.frame(player, MessageFrame.MessageId.NO_JOINED_PARTY);
					this.plugin.info(player, langUtils.formatException(e, "Exceptions.Not-Joined"));
					this.frame(player, MessageFrame.MessageId.NO_JOINED_PARTY);
					return;
				}

				this.frame(player, MessageFrame.MessageId.PARTY_DISBANDED);
				this.plugin.info(player, langUtils.format("Disband.Disbanded", "displayName", myParties.getDisplayName()));
				this.frame(player, MessageFrame.MessageId.PARTY_DISBANDED);

				for (String partyPlayerUniqueId : myParties.getParties()) {
					PartyUtils targetPlayer = this.plugin.getPartyManager().getPlayer(partyPlayerUniqueId);
					LanguageUtils targetLangUtils = this.plugin.getLanguageManager().getPlayer(targetPlayer.getUniqueId());

					this.frame(targetPlayer.getUniqueId(), MessageFrame.MessageId.PARTY_DISBANDED);
					this.plugin.info(targetPlayer.getUniqueId(), targetLangUtils.format("Disband.Disbanded", "displayName", myParties.getDisplayName()));
					this.frame(targetPlayer.getUniqueId(), MessageFrame.MessageId.PARTY_DISBANDED);

				}

				myParties.disband();
				return;
			}

			if (args[0].equalsIgnoreCase("kickoffline")) {
				if (!myParties.isJoinedParty()) {
					this.frame(player, MessageFrame.MessageId.NO_JOINED_PARTY);
					this.plugin.info(player, langUtils.getString("No-Joined-The-Party"));
					this.frame(player, MessageFrame.MessageId.NO_JOINED_PARTY);
					return;
				}

				PartyUtils partyLeader;
				try {
					partyLeader = myParties.getPartyLeader();
				} catch (NotJoinedException e) {
					e.printStackTrace();
					return;
				}
				if (!partyLeader.getUniqueId().equals(myParties.getUniqueId())) {
					return;
				}

				boolean found = false;

				for (String stringUniqueId : partyLeader.getParties()) {
					UUID uniqueId = UUID.fromString(stringUniqueId);
					ProxiedPlayer member = this.plugin.getProxy().getPlayer(uniqueId);
					if (member == null) {
						try {
							partyLeader.remove(uniqueId);

							String displayName = plugin.getFriendManager().getPlayer(uniqueId).getDisplayName();

							this.frame(player, MessageFrame.MessageId.PARTY_MEMBER_REMOVED);
							this.plugin.info(player, langUtils.format("Remove-Party.Member-Removed", "targetDisplayName", displayName));
							this.frame(player, MessageFrame.MessageId.PARTY_MEMBER_REMOVED);

							for (String partyPlayerUniqueId : myParties.getParties()) {
								ProxiedPlayer partyPlayer = this.plugin.getProxy().getPlayer(partyPlayerUniqueId);
								LanguageUtils targetLangUtils = this.plugin.getLanguageManager().getPlayer(partyPlayerUniqueId);

								this.frame(partyPlayer, MessageFrame.MessageId.PARTY_MEMBER_REMOVED);
								this.plugin.info(partyPlayer, targetLangUtils.format("Remove-Party.Member-Removed", "targetDisplayName", displayName));
								this.frame(partyPlayer, MessageFrame.MessageId.PARTY_MEMBER_REMOVED);
							}
							found = true;
						} catch (NotJoinedException e) {
						}
					}
				}
				if (partyLeader.getParties().isEmpty()) {
					plugin.set("Parties." + myParties.getUniqueId().toString() + ".Currently-Joined-Party", "NONE");
					plugin.set("Parties." + myParties.getUniqueId().toString() + ".Party-List", new ArrayList<>());
					this.frame(player, MessageFrame.MessageId.PARTY_DISBANDED);
					this.plugin.info(player, langUtils.format("Disband.Disbanded", "displayName", myParties.getDisplayName()));
					this.frame(player, MessageFrame.MessageId.PARTY_DISBANDED);
				}
				if (!found) {
					this.frame(player, MessageFrame.MessageId.PARTY_KICKOFFLINE_ALL_ONLINE);
					this.plugin.info(player, langUtils.getString("KickOffline.AllOnline"));
					this.frame(player, MessageFrame.MessageId.PARTY_KICKOFFLINE_ALL_ONLINE);
				}
				return;
			}

			if (args[0].equalsIgnoreCase("help")) {
				this.printHelp(player);
				return;
			}

			if (args[0].equalsIgnoreCase("chat")) {
				if (args.length > 1) {
					String message = "";
					for (int i = 1; i < args.length; i++) {
						message += args[i] + " ";
					}
					message = message.trim();

					PartyUtils partyLeader;
					try {
						partyLeader = myParties.getPartyLeader();
					} catch (NotJoinedException e) {
						return;
					}

					try {
						partyLeader.partyChat(player, message);
					} catch (NotJoinedException e) {
						this.frame(player, MessageFrame.MessageId.CHAT_NEED_PARTY);
						this.plugin.info(player, langUtils.getString("Chat.NeedInAParty"));
						this.frame(player, MessageFrame.MessageId.CHAT_NEED_PARTY);
						return;
					}
					return;
				}
				this.frame(player, MessageFrame.MessageId.PARTY_CHAT_USAGE);
				this.plugin.info(player, langUtils.getString("Chat.ChatUsage"));
				this.frame(player, MessageFrame.MessageId.PARTY_CHAT_USAGE);
				return;
			}

			this.invite(player, myParties, args[0]);
			return;
		}
		this.printHelp(player);
	}

	private void printHelp(ProxiedPlayer player) {
		LanguageUtils langUtils = this.plugin.getLanguageManager().getPlayer(player);

		this.frame(player, MessageFrame.MessageId.PARTY_HELP);
		this.plugin.info(player, langUtils.getString("Help-Party.Command"));
		this.plugin.info(player, langUtils.getString("Help-Party.Help"));
		this.plugin.info(player, langUtils.getString("Help-Party.Chat"));
		this.plugin.info(player, langUtils.getString("Help-Party.Invite"));
		this.plugin.info(player, langUtils.getString("Help-Party.Leave"));
		this.plugin.info(player, langUtils.getString("Help-Party.List"));
		this.plugin.info(player, langUtils.getString("Help-Party.Remove"));
		this.plugin.info(player, langUtils.getString("Help-Party.Warp"));
		this.plugin.info(player, langUtils.getString("Help-Party.Accept"));
		this.plugin.info(player, langUtils.getString("Help-Party.Toggle"));
		this.plugin.info(player, langUtils.getString("Help-Party.Disband"));
		this.plugin.info(player, langUtils.getString("Help-Party.Promote"));
		this.plugin.info(player, langUtils.getString("Help-Party.Demote"));
		this.plugin.info(player, langUtils.getString("Help-Party.Transfer"));
		this.plugin.info(player, langUtils.getString("Help-Party.KickOffline"));
		this.plugin.info(player, langUtils.getString("Help-Party.Setting"));
		if (player.hasPermission(Permissions.ADMIN) || player.hasPermission(Permissions.PARTY_HIJACK)) {
			this.plugin.info(player, langUtils.getString("Help-Party.Hijack"));
		}
		this.frame(player, MessageFrame.MessageId.PARTY_HELP);
	}

	private void invite(ProxiedPlayer player, PartyUtils myParties, String args) {
		LanguageUtils langUtils = this.plugin.getLanguageManager().getPlayer(player);
		PartyUtils leader = myParties;
		if (myParties.isJoinedParty()) {
			try { leader = myParties.getPartyLeader(); } catch (NotJoinedException ignored) { }
		}
		if (!leader.getUniqueId().equals(player.getUniqueId())
				&& !leader.isPartyModerator(player.getUniqueId())
				&& !this.plugin.getBoolean("Parties." + leader.getUniqueId() + ".AllInvite")) {
			this.plugin.infoFramed(player, langUtils.getString("Party-AllInvite.No-Invite-Permission"), MessageFrame.MessageId.PARTY_ALL_INVITE_NO_PERMISSION);
			return;
		}
		final PartyUtils invitationParty = leader;

		UUID target = this.plugin.getPlayerManager().getPlayerUniqueId(args);
		if (target == null) {
			this.frame(player, MessageFrame.MessageId.PLAYER_NOT_FOUND);
			this.plugin.info(player, langUtils.format("Cant-Find", "name", args));
			this.frame(player, MessageFrame.MessageId.PLAYER_NOT_FOUND);
			return;
		}
		PartyUtils targetParties = this.plugin.getPartyManager().getPlayer(target);
		LanguageUtils targetLangUtils = this.plugin.getLanguageManager().getPlayer(target);

		if (targetParties.getPlayer() == null) {
			this.frame(player, MessageFrame.MessageId.TELL_OFFLINE);
			this.plugin.info(player, langUtils.format("Tell-Command.Offline", "targetDisplayName", targetParties.getDisplayName()));
			this.frame(player, MessageFrame.MessageId.TELL_OFFLINE);
			return;
		}

		try {
			invitationParty.addRequest(target);
		} catch (Exception e) {
			this.plugin.infoFramed(player, langUtils.formatException(e, "Exceptions.Havent-Received-Invite", "targetDisplayName", targetParties.getDisplayName()),
					MessageFrame.MessageId.PARTY_INVITE_ERROR);
			return;
		}

		this.plugin.infoFramed(player, langUtils.format("Invite.Request.Sent",
				"displayName", invitationParty.getDisplayName(),
				"targetDisplayName", targetParties.getDisplayName()), MessageFrame.MessageId.PARTY_INVITE_SENT);

		for (String partyPlayerUniqueId : invitationParty.getParties()) {
			UUID uniqueId = UUID.fromString(partyPlayerUniqueId);
			LanguageUtils pLangUtils = this.plugin.getLanguageManager().getPlayer(uniqueId);
			this.plugin.infoFramed(uniqueId, pLangUtils.format("Invite.Request.Party-Notice",
					"displayName", invitationParty.getDisplayName(),
					"targetDisplayName", targetParties.getDisplayName()), MessageFrame.MessageId.PARTY_INVITE_NOTICE);
		}

		String clickHere = targetLangUtils.getString("Invite.Request.Click-here.Here");
		String leaderName = this.plugin.getString("Parties." + invitationParty.getUniqueId() + ".Name");
		String clickToRun = targetLangUtils.format("Invite.Request.Click-here.Command", "name", leaderName);
		TextComponent invite = MessageBuilder.get(targetLangUtils.format("Invite.Request.Click-here.Receive",
				"displayName", invitationParty.getDisplayName()));
		TextComponent click = MessageBuilder.get(clickHere, "/party accept " + leaderName, ChatColor.GOLD, clickToRun, false);
		TextComponent accept = MessageBuilder.get(targetLangUtils.getString("Invite.Request.Click-here.Accept"),
				"/party accept " + leaderName, ChatColor.YELLOW, clickToRun, false);
		this.plugin.infoFramed(target, MessageBuilder.append(invite, click, accept), MessageFrame.MessageId.PARTY_INVITE_RECEIVED);
		try {
			this.plugin.scheduleExpiry("party:" + invitationParty.getUniqueId() + ":" + targetParties.getUniqueId(), () -> {

			try {
				invitationParty.removeRequest(target);
			} catch (NotInvitedException e) {
				return;
			}

			this.frame(player, MessageFrame.MessageId.PARTY_INVITE_EXPIRED_SELF);
			plugin.info(player, langUtils.format("Invite.Request.Expired.Your-Self", "targetDisplayName", targetParties.getDisplayName()));
			this.frame(player, MessageFrame.MessageId.PARTY_INVITE_EXPIRED_SELF);

			if (invitationParty.getParties().size() == 0) {
				this.frame(player, MessageFrame.MessageId.PARTY_ALL_LEFT);
				plugin.info(player, langUtils.getString("Invite.All-Left"));
				this.frame(player, MessageFrame.MessageId.PARTY_ALL_LEFT);
			}

			this.frame(target, MessageFrame.MessageId.PARTY_INVITE_EXPIRED_TARGET);
			plugin.info(target, targetLangUtils.format("Invite.Request.Expired.Target", "displayName", invitationParty.getDisplayName()));
			this.frame(target, MessageFrame.MessageId.PARTY_INVITE_EXPIRED_TARGET);
			}, 1, TimeUnit.MINUTES);
		} catch (IllegalStateException rejected) {
			try { invitationParty.removeRequest(target); } catch (NotInvitedException ignored) { }
			throw rejected;
		}
	}

}
