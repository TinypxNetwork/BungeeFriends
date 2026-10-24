package net.simplyrin.bungeefriends.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.Test;

import net.md_5.bungee.config.Configuration;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.TextComponent;
import net.simplyrin.bungeefriends.tools.Config;

public class MessageOrderTest {
	private Configuration english() {
		return Config.getConfig(getClass().getResourceAsStream("/languages/English.yml"));
	}

	@Test
	public void bundledOrdersResolveForBothLanguages() {
		Configuration english = english();
		Configuration chinese = Config.getConfig(getClass().getResourceAsStream("/languages/Chinese.yml"));
		List<String> warnings = new ArrayList<>();
		for (String name : english.getSection("Message-Order").getKeys()) {
			List<String> expected = english.getStringList("Message-Order." + name);
			assertEquals(name, expected, MessageOrder.resolve(english, english, english, name, warnings::add));
			assertEquals(name, expected, MessageOrder.resolve(chinese, chinese, english, name, warnings::add));
		}
		assertTrue(warnings.toString(), warnings.isEmpty());
	}

	@Test
	public void customOrderCanReorderRepeatAndIncludeCustomMessage() {
		Configuration custom = new Configuration();
		custom.set("Custom.Footer", "Goodbye");
		custom.set("Message-Order.Party-Help", Arrays.asList("Help-Party.Invite", "Custom.Footer", "Help-Party.Invite"));
		assertEquals(Arrays.asList("Help-Party.Invite", "Custom.Footer", "Help-Party.Invite"),
				MessageOrder.resolve(custom, english(), english(), "Party-Help", warning -> { throw new AssertionError(warning); }));
	}

	@Test
	public void blankLineCanBePlacedAndRepeatedInAnyOrder() {
		Configuration custom = new Configuration();
		custom.set("Message-Order.Party-Help", Arrays.asList("Help-Party.Command", "@blank", "@blank", "Help-Party.Invite"));
		custom.set("Message-Order.Console-Help", Arrays.asList("Help.Lang", "@blank", "Help.Reload"));
		assertEquals(Arrays.asList("Help-Party.Command", "@blank", "@blank", "Help-Party.Invite"),
				MessageOrder.resolve(custom, english(), english(), "Party-Help", warning -> { throw new AssertionError(warning); }));
		assertEquals(Arrays.asList("Help.Lang", "@blank", "Help.Reload"),
				MessageOrder.resolve(custom, english(), english(), "Console-Help", warning -> { throw new AssertionError(warning); }));
	}

	@Test
	public void oldLanguageFileAndInvalidOrderUseBundledOrder() {
		Configuration bundled = english();
		Configuration custom = new Configuration();
		List<String> expected = bundled.getStringList("Message-Order.Party-List");
		assertEquals(expected, MessageOrder.resolve(custom, bundled, bundled, "Party-List", warning -> { }));
		custom.set("Message-Order.Party-List", Arrays.asList("List.Party-Leader", "@unknown"));
		List<String> warnings = new ArrayList<>();
		assertEquals(expected, MessageOrder.resolve(custom, bundled, bundled, "Party-List", warnings::add));
		assertEquals(1, warnings.size());
	}

	@Test
	public void emptyOrderSuppressesOutputAndActionsRemainOneMovableBlock() {
		Configuration custom = new Configuration();
		custom.set("Message-Order.Friend-List", Collections.emptyList());
		assertEquals(Collections.emptyList(), MessageOrder.resolve(custom, english(), english(), "Friend-List", warning -> { }));
		assertTrue(MessageOrder.blocksFor("Friend-Request-Received").contains("@actions"));
		assertEquals("[ACCEPT]", MessageOrder.withoutLeadingLineBreak("\n[ACCEPT]"));
	}

	@Test
	public void hiddenHelpLineIsSkippedAfterReordering() {
		assertEquals(Arrays.asList("Help-Party.Invite", "Help-Party.Help"),
				MessageOrder.visible(Arrays.asList("Help-Party.Invite", "Help-Party.Hijack", "Help-Party.Help"),
						Collections.singleton("Help-Party.Hijack")));
	}

	@Test
	public void actionBlockKeepsClickAndHoverAfterMovingToOwnLine() {
		TextComponent action = MessageBuilder.get(MessageOrder.withoutLeadingLineBreak("\n[ACCEPT]"),
				"/friend accept Alex", ChatColor.GREEN, "Accept request", true);
		List<TextComponent> lines = MessageBuilder.splitLines(action);
		assertEquals(1, lines.size());
		assertEquals("[ACCEPT]", lines.get(0).toPlainText());
		assertNotNull(lines.get(0).getExtra().get(0).getClickEvent());
		assertNotNull(lines.get(0).getExtra().get(0).getHoverEvent());
	}

	@Test
	public void copiedLanguageFileKeepsQuotedBlockItems() throws Exception {
		Path file = Files.createTempFile("message-order-", ".yml");
		try {
			Config.saveConfig(english(), file.toFile());
			Configuration copied = Config.getConfig(file.toFile());
			assertEquals(Arrays.asList("@pagination", "@entries"),
					MessageOrder.resolve(copied, english(), english(), "Friend-List", warning -> { throw new AssertionError(warning); }));
		} finally {
			Files.deleteIfExists(file);
		}
	}

	@Test
	public void bundledGuideExplainsPaginationAndSourceKeys() throws Exception {
		try (InputStream guide = getClass().getResourceAsStream("/message-order.md")) {
			assertNotNull(guide);
			ByteArrayOutputStream contents = new ByteArrayOutputStream();
			byte[] buffer = new byte[1024];
			for (int read; (read = guide.read(buffer)) != -1;) contents.write(buffer, 0, read);
			String text = new String(contents.toByteArray(), StandardCharsets.UTF_8);
			assertTrue(text.contains("@pagination"));
			assertTrue(text.contains("List.Page"));
			assertTrue(text.contains("Block.List-Page"));
			assertTrue(text.contains("Pagination.Previous"));
		}
	}
}
