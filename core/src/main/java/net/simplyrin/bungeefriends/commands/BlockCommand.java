package net.simplyrin.bungeefriends.commands;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.plugin.Command;
import net.md_5.bungee.api.plugin.TabExecutor;
import net.simplyrin.bungeefriends.Main;
import net.simplyrin.bungeefriends.exceptions.AlreadyAddedException;
import net.simplyrin.bungeefriends.exceptions.NotAddedException;
import net.simplyrin.bungeefriends.messages.MessageFrame;
import net.simplyrin.bungeefriends.messages.Messages;
import net.simplyrin.bungeefriends.tools.ThreadPool;
import net.simplyrin.bungeefriends.utils.FriendManager.FriendUtils;
import net.simplyrin.bungeefriends.messages.MessageService;
import net.simplyrin.bungeefriends.utils.MessageOrder;
import net.simplyrin.bungeefriends.utils.MessageFormatter;
import net.simplyrin.bungeefriends.utils.PaginationMessage;

public class BlockCommand extends Command implements TabExecutor {
	private final Main plugin;

	public BlockCommand(Main plugin, String name) {
		super(name);
		this.plugin = plugin;
	}

	@Override
	public void execute(CommandSender sender, String[] args) {
		if (!(sender instanceof ProxiedPlayer)) {
			sender.sendMessage(plugin.getMessageService().getString(Messages.INGAME_ONLY));
			return;
		}
		ThreadPool.run(() -> run((ProxiedPlayer) sender, args));
	}

	private void run(ProxiedPlayer player, String[] args) {
		MessageService messages = plugin.getMessageService();
		FriendUtils friends = plugin.getFriendManager().getPlayer(player);
		if (args.length == 0 || "help".equalsIgnoreCase(args[0])) {
			MessageOrder.sendPlayer(plugin, player, messages, "Block-Help", MessageFrame.MessageId.BLOCK_HELP,
					Collections.emptyMap(), null, Collections.emptySet());
			return;
		}
		String action = args[0].toLowerCase(Locale.ROOT);
		if ("list".equals(action)) {
			int page = 1;
			if (args.length > 1) {
				try { page = Integer.parseInt(args[1]); } catch (NumberFormatException ignored) { }
			}
			List<String> blocked = friends.getIgnoreList();
			if (blocked.isEmpty()) {
				plugin.infoFramed(player, messages.getString("Ignore.Empty"), MessageFrame.MessageId.BLOCK_EMPTY);
				return;
			}
			int total = (blocked.size() + 7) / 8;
			page = Math.max(1, Math.min(page, total));
			List<String> entries = new ArrayList<>();
			for (int index = (page - 1) * 8; index < Math.min(page * 8, blocked.size()); index++) {
				FriendUtils target = plugin.getFriendManager().getPlayer(UUID.fromString(blocked.get(index)));
				entries.add(messages.format("Block.List-Format",
						"index", index + 1,
						"targetDisplayName", target.getDisplayName()));
			}
			Map<String, MessageOrder.Block> blocks = new HashMap<>();
			blocks.put("@pagination", MessageOrder.Block.components(Collections.singletonList(
					PaginationMessage.build(messages, messages.getString("Block.List-Page"), "/block list ", page, total)), false));
			blocks.put("@entries", MessageOrder.Block.text(entries, true));
			MessageOrder.sendPlayer(plugin, player, messages, "Block-List", MessageFrame.MessageId.BLOCK_LIST_PAGE,
					MessageFormatter.values("currentPage", page, "maxPage", total, "size", blocked.size()), blocks, Collections.emptySet());
			return;
		}
		if ("removeall".equals(action)) {
			synchronized (plugin.getDataManager()) {
				plugin.set("Player." + player.getUniqueId() + ".IgnoreList", new ArrayList<String>());
				if (!plugin.isEnabledMySQL()) plugin.getDataManager().save();
			}
			plugin.infoFramed(player, messages.getString("Block.RemoveAll-Done"), MessageFrame.MessageId.BLOCK_REMOVE_ALL_DONE);
			return;
		}
		if (!"add".equals(action) && !"remove".equals(action)) {
			MessageOrder.sendPlayer(plugin, player, messages, "Block-Unknown", MessageFrame.MessageId.BLOCK_COMMAND,
					Collections.singletonMap("argument", args[0]), Collections.singletonMap("@blockHelp",
						MessageOrder.Block.text(buildHelpLines(messages), true)), Collections.emptySet());
			return;
		}
		if (args.length < 2) {
			plugin.infoFramed(player, messages.getString("Block." + ("add".equals(action) ? "Add" : "Remove")),
					"add".equals(action) ? MessageFrame.MessageId.BLOCK_ADD : MessageFrame.MessageId.BLOCK_REMOVE);
			return;
		}
		UUID targetId = plugin.getPlayerManager().getPlayerUniqueId(args[1]);
		if (targetId == null) {
			plugin.infoFramed(player, messages.format("Cant-Find", "name", args[1]), MessageFrame.MessageId.PLAYER_NOT_FOUND);
			return;
		}
		if (targetId.equals(player.getUniqueId())) {
			plugin.infoFramed(player, messages.getString("Block.Self"), MessageFrame.MessageId.BLOCK_SELF);
			return;
		}
		FriendUtils target = plugin.getFriendManager().getPlayer(targetId);
		try {
			if ("add".equals(action)) friends.addIgnore(targetId);
			else friends.removeIgnore(targetId);
			plugin.infoFramed(player, messages.format("Ignore." + ("add".equals(action) ? "Added" : "Removed"),
					"targetDisplayName", target.getDisplayName()),
					"add".equals(action) ? MessageFrame.MessageId.IGNORE_ADDED : MessageFrame.MessageId.IGNORE_REMOVED,
					"add".equals(action) ? null : MessageFrame.MessageId.IGNORE_NOT_ADDED);
		} catch (AlreadyAddedException e) {
			plugin.infoFramed(player, messages.getString("Ignore.AlreadyAdded"), MessageFrame.MessageId.IGNORE_ALREADY_ADDED);
		} catch (NotAddedException e) {
			plugin.infoFramed(player, messages.getString("Ignore.NotAdded"), MessageFrame.MessageId.IGNORE_NOT_ADDED);
		}
	}

	static String buildHelp(MessageService messages) {
		return String.join("\n", buildHelpLines(messages));
	}

	private static List<String> buildHelpLines(MessageService messages) {
		List<String> lines = new ArrayList<>();
		for (String key : messages.getOrder("Block-Help")) if (!key.startsWith("@")) lines.add(messages.getString(key));
		return lines;
	}

	static String buildUnknownArgumentMessage(String unknownArgument, String help) {
		return unknownArgument + '\n' + help;
	}

	@Override
	public Iterable<String> onTabComplete(CommandSender sender, String[] args) {
		List<String> matches = new ArrayList<>();
		if (!plugin.getBoolean("Plugin.Enable-Tab-Complete") || args == null || args.length == 0) return matches;
		String input = args[args.length - 1].toLowerCase(Locale.ROOT);
		if (args.length == 1) {
			for (String choice : new String[] {"add", "help", "list", "remove", "removeall"})
				if (choice.startsWith(input)) matches.add(choice);
		} else if (args.length == 2 && (args[0].equalsIgnoreCase("add") || args[0].equalsIgnoreCase("remove"))
				&& sender instanceof ProxiedPlayer && !input.isEmpty() && ((ProxiedPlayer) sender).getServer() != null) {
			String server = ((ProxiedPlayer) sender).getServer().getInfo().getName();
			for (ProxiedPlayer player : plugin.getProxy().getPlayers())
				if (player.getServer() != null && player.getServer().getInfo().getName().equals(server)
						&& player.getName().toLowerCase(Locale.ROOT).startsWith(input)) matches.add(player.getName());
		}
		return matches;
	}
}
