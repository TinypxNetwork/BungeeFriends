package net.simplyrin.bungeefriends.utils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.config.Configuration;
import net.simplyrin.bungeefriends.Main;
import net.simplyrin.bungeefriends.messages.MessageFrame;
import net.simplyrin.bungeefriends.utils.LanguageManager.LanguageUtils;

/** Ordered, translated lines for outputs assembled from several messages. */
public final class MessageOrder {
	private static final String BLANK = "@blank";
	private static final Object BLANK_LINE = new Object();
	private static final Map<String, Set<String>> BLOCKS = new HashMap<>();
	static {
		for (String name : Arrays.asList("Friend-List", "Friend-Legacy-List", "Block-List"))
			BLOCKS.put(name, new HashSet<>(Arrays.asList("@pagination", "@entries")));
		for (String name : Arrays.asList("Friend-Requests", "Ignore-List"))
			BLOCKS.put(name, Collections.singleton("@entries"));
		BLOCKS.put("Block-Unknown", Collections.singleton("@blockHelp"));
		BLOCKS.put("Friend-Request-Received", Collections.singleton("@actions"));
		BLOCKS.put("Party-Invite-Received", Collections.singleton("@actions"));
	}

	private MessageOrder() { }

	public static Set<String> blocksFor(String name) {
		return BLOCKS.getOrDefault(name, Collections.emptySet());
	}

	public static List<String> resolve(Configuration selected, Configuration bundled, Configuration english,
			String name, Consumer<String> warning) {
		String path = "Message-Order." + name;
		for (Configuration source : new Configuration[] {selected, bundled, english}) {
			if (source == null || !source.contains(path)) continue;
			Object raw = source.get(path);
			if (!(raw instanceof List)) {
				warning.accept(path + " must be a list of message keys");
				continue;
			}
			List<String> order = new ArrayList<>();
			boolean valid = true;
			for (Object item : (List<?>) raw) {
				if (!(item instanceof String) || ((String) item).trim().isEmpty()) { valid = false; break; }
				String key = ((String) item).trim();
				if (key.startsWith("@")) valid = BLANK.equals(key) || blocksFor(name).contains(key);
				else valid = isMessageKey(selected, key) || isMessageKey(bundled, key) || isMessageKey(english, key);
				if (!valid) break;
				order.add(key);
			}
			if (valid) return order;
			warning.accept(path + " contains an unknown message key or block; using the bundled order");
		}
		return Collections.emptyList();
	}

	private static boolean isMessageKey(Configuration config, String key) {
		return config != null && config.get(key) instanceof String;
	}

	public static final class Block {
		private final List<?> lines;
		private final boolean prefixed;

		private Block(List<?> lines, boolean prefixed) {
			this.lines = lines;
			this.prefixed = prefixed;
		}

		public static Block text(List<String> lines, boolean prefixed) { return new Block(lines, prefixed); }
		public static Block components(List<TextComponent> lines, boolean prefixed) { return new Block(lines, prefixed); }
	}

	public static String withoutLeadingLineBreak(String text) {
		if (text == null) return "";
		if (text.startsWith("\r\n")) return text.substring(2);
		return text.startsWith("\n") ? text.substring(1) : text;
	}

	static List<String> visible(List<String> order, Set<String> hidden) {
		if (hidden == null || hidden.isEmpty()) return order;
		List<String> result = new ArrayList<>();
		for (String key : order) if (!hidden.contains(key)) result.add(key);
		return result;
	}

	public static void sendPlayer(Main plugin, ProxiedPlayer player, LanguageUtils language, String name,
			MessageFrame.MessageId frame, Map<String, ?> values, Map<String, Block> blocks, Set<String> hidden) {
		sendPlayer(plugin, player, language, name, frame, null, values, null, blocks, hidden);
	}

	public static void sendPlayer(Main plugin, ProxiedPlayer player, LanguageUtils language, String name,
			MessageFrame.MessageId frame, MessageFrame.MessageId legacyFrame, Map<String, ?> values,
			Map<String, String> replacements, Map<String, Block> blocks, Set<String> hidden) {
		if (player == null) return;
		List<Object> output = new ArrayList<>();
		List<Boolean> prefixes = new ArrayList<>();
		for (String key : visible(language.getOrder(name), hidden)) {
			if (BLANK.equals(key)) {
				output.add(BLANK_LINE);
				prefixes.add(false);
				continue;
			}
			if (key.startsWith("@")) {
				Block block = blocks == null ? null : blocks.get(key);
				if (block == null) continue;
				for (Object line : block.lines) {
					if (line == null || (line instanceof TextComponent
							? MessageBuilder.splitLines((TextComponent) line).isEmpty()
							: MessageBuilder.splitLines((String) line).isEmpty())) continue;
					output.add(line);
					prefixes.add(block.prefixed);
				}
			} else {
				String text = replacements != null && replacements.containsKey(key) ? replacements.get(key) : language.format(key, values);
				if (MessageBuilder.splitLines(text).isEmpty()) continue;
				output.add(text);
				prefixes.add(true);
			}
		}
		if (output.isEmpty()) return;
		plugin.infoFrame(player, frame, legacyFrame);
		for (int i = 0; i < output.size(); i++) {
			Object line = output.get(i);
			if (line == BLANK_LINE) {
				player.sendMessage(" ");
				continue;
			}
			boolean prefixed = prefixes.get(i);
			if (line instanceof TextComponent) {
				if (prefixed) plugin.info(player, (TextComponent) line);
				else for (TextComponent part : MessageBuilder.splitLines((TextComponent) line)) player.sendMessage(part);
			} else if (prefixed) plugin.info(player, (String) line);
			else for (String part : MessageBuilder.splitLines((String) line))
				player.sendMessage(ChatColor.translateAlternateColorCodes('&', part));
		}
		plugin.infoFrame(player, frame, legacyFrame);
	}

	public static void sendConsole(Main plugin, LanguageUtils language, String name, MessageFrame.MessageId frame,
			Map<String, String> replacements, UnaryOperator<String> transform) {
		List<Object> output = new ArrayList<>();
		for (String key : language.getOrder(name)) {
			if (BLANK.equals(key)) {
				output.add(BLANK_LINE);
				continue;
			}
			if (key.startsWith("@")) continue;
			String line = replacements != null && replacements.containsKey(key) ? replacements.get(key) : language.getString(key);
			line = transform == null ? line : transform.apply(line);
			if (line != null && !line.isEmpty()) output.add(line);
		}
		if (output.isEmpty()) return;
		plugin.infoFrameConsole(frame);
		for (Object line : output) {
			if (line == BLANK_LINE) plugin.getProxy().getConsole().sendMessage(" ");
			else plugin.info((String) line);
		}
		plugin.infoFrameConsole(frame);
	}
}
