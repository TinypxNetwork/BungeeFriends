package net.simplyrin.bungeefriends.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.InputStream;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.Test;

import net.md_5.bungee.config.Configuration;
import net.simplyrin.bungeefriends.tools.Config;

public class MessageResourcesTest {
	@Test
	public void bundledMessagesContainCommandKeys() throws java.io.IOException {
		try (InputStream stream = getClass().getResourceAsStream("/messages.yml")) {
			Configuration config = Config.getConfig(stream);
			for (String key : Arrays.asList("Block.Self", "Block.List-Format", "Block.RemoveAll-Done",
					"Status-Command.Usage", "Status-Command.Disabled", "Status.ChatBar.Busy",
					"Status.ActionBar.AppearOffline", "Warp.Blocked", "Warp.No-Server",
					"Warp.Confirm", "Warp.External-Unavailable",
					"Requests.Entry", "Note.Usage", "Note.Description.Usage", "Note.Description.TooLong",
					"Prefix.TooLong", "Prefix.MustBeFriends", "Prefix.Unset", "Prefix.Cleared",
					"Console-Prefix.Usage", "Console-Prefix.To", "Help.Prefix", "Help.Console-Prefix",
					"Help.Note-Description",
					"Party-Setting.Usage", "Party-Private.No-Permission")) {
				assertFalse(key, config.getString(key).isEmpty());
			}
			Set<String> keys = new HashSet<>();
			collectKeys(config, "", keys);
			assertFalse("contains removed updater keys", keys.stream().anyMatch(key -> key.startsWith("Lang.Updater")));
		}
		assertNull(getClass().getResourceAsStream("/languages/available.yml"));
		assertNull(getClass().getResourceAsStream("/languages/English.yml"));
		assertNull(getClass().getResourceAsStream("/languages/Chinese.yml"));
		Configuration config = Config.getConfig(getClass().getResourceAsStream("/messages.yml"));
		assertFalse(config.contains("Lang"));
		assertFalse(config.contains("Help.Lang"));
		assertFalse(config.contains("Help-Party.Lang"));
		assertFalse(config.contains("Message-Order.Friend-Language"));
		assertFalse(config.contains("Message-Order.Console-Language"));
		assertTrue(config.getString("Reload.Usage").contains("all|config"));
		assertFalse(config.getString("Reload.Usage").contains("lang"));
		assertFalse(config.getString("Console-Only").isEmpty());
		assertFalse(config.getString("Reload.Messages-Failed").isEmpty());
	}

	private void collectKeys(Configuration section, String prefix, Set<String> keys) {
		for (String name : section.getKeys()) {
			String path = prefix + name;
			Object value = section.get(name);
			if (value instanceof Configuration) collectKeys((Configuration) value, path + ".", keys);
			else keys.add(path);
		}
	}

	@Test
	public void mergedMessagesKeepNewlinesAndCanonicalKeysOnly() {
		Configuration config = Config.getConfig(getClass().getResourceAsStream("/messages.yml"));
		Set<String> keys = new HashSet<>();
		collectKeys(config, "", keys);
		assertFalse("contains Ingame_Only", keys.contains("Ingame_Only"));
		assertFalse("contains No_Permission", keys.contains("No_Permission"));
		assertFalse("contains Logout.One", keys.contains("Logout.One"));
		assertFalse("contains Logout.Two", keys.contains("Logout.Two"));
		assertFalse("contains Logout.Three", keys.contains("Logout.Three"));
		assertFalse("contains Add.5-Minutes", keys.contains("Add.5-Minutes"));
		assertFalse("contains Invite.Request.Sent.Invited", keys.contains("Invite.Request.Sent.Invited"));
		assertFalse("contains Invite.Request.Sent.60-Seconds", keys.contains("Invite.Request.Sent.60-Seconds"));
		assertFalse("contains Warp.Confirm-Usage", keys.contains("Warp.Confirm-Usage"));
		assertFalse("contains Party-Mute.Info-Enabled", keys.contains("Party-Mute.Info-Enabled"));
		assertFalse("contains Party-Mute.Muted-1", keys.contains("Party-Mute.Muted-1"));
		assertFalse("contains Party-Mute.Muted-2", keys.contains("Party-Mute.Muted-2"));
		assertFalse("contains List.DontHave.One", keys.contains("List.DontHave.One"));
		assertFalse("contains List.DontHave.Two", keys.contains("List.DontHave.Two"));
		assertFalse("contains Ignore.Havent.One", keys.contains("Ignore.Havent.One"));
		assertFalse("contains Ignore.Havent.Two", keys.contains("Ignore.Havent.Two"));
		assertFalse("contains Prefix.Reset", keys.contains("Prefix.Reset"));
		assertFalse("contains Prefix.ResetAll", keys.contains("Prefix.ResetAll"));
		assertTrue("Add.Sent has no newline", config.getString("Add.Sent").contains("\n"));
		assertTrue("Logout.Leader-Disconnected has no newline", config.getString("Logout.Leader-Disconnected").contains("\n"));
		assertTrue("Invite.Request.Sent has no newline", config.getString("Invite.Request.Sent").contains("\n"));
		assertTrue("Add.Accept.Prefix has no leading newline", config.getString("Add.Accept.Prefix").startsWith("\n"));
		assertTrue("Invite button has no leading newline", config.getString("Invite.Request.Click-here.Here").startsWith("\n"));
	}

	@Test
	public void chinesePartyAndFriendTranslationsUseCanonicalPlaceholders() {
		Configuration chinese = Config.getConfig(getClass().getResourceAsStream("/messages.yml"));
		assertTrue(chinese.getString("List.Hover-Online").contains("添加时间"));
		assertTrue(chinese.getString("List.Hover-Online").contains("最后上线"));
		assertTrue(chinese.getString("List.Hover-Online").contains("距今"));
		assertTrue(chinese.getString("List.Hover-Offline").contains("状态: &c离线"));
		assertTrue(chinese.getString("Warp.Confirm").contains("%count%"));
		assertTrue(chinese.getString("Warp.Confirm").contains("%servers%"));
		assertTrue(chinese.getString("Warp.Confirm").contains("%duration%"));
		assertTrue(chinese.getString("Logout.Leader-Disconnected").contains("%duration%"));
		assertTrue(chinese.getString("Logout.Disband-When-Empty").contains("%duration%"));
		assertFalse(chinese.getString("Logout.Leader-Disconnected").contains("%time"));
		assertFalse(chinese.getString("Logout.Disband-When-Empty").contains("%time"));
	}

	@Test
	public void bundledPlaceholdersAreCanonical() {
		Map<String, String> messages = values(Config.getConfig(getClass().getResourceAsStream("/messages.yml")));
		for (Map.Entry<String, String> entry : messages.entrySet()) assertCanonical(entry.getKey(), entry.getValue());
	}

	private Map<String, String> values(Configuration section) {
		Map<String, String> values = new LinkedHashMap<>();
		collectValues(section, "", values);
		return values;
	}

	private void collectValues(Configuration section, String prefix, Map<String, String> values) {
		for (String name : section.getKeys()) {
			String path = prefix + name;
			Object value = section.get(name);
			if (value instanceof Configuration) collectValues((Configuration) value, path + ".", values);
			else if (value instanceof String) values.put(path, (String) value);
		}
	}

	private void assertCanonical(String key, String value) {
		Matcher matcher = Pattern.compile("(?<!%)%{1,2}[A-Za-z][A-Za-z0-9]*%{0,2}").matcher(value);
		while (matcher.find())
			assertTrue(key + " contains a non-canonical placeholder: " + matcher.group(),
				matcher.group().matches("%[A-Za-z][A-Za-z0-9]*%"));
	}

	@Test
	public void formatterUsesExactTokensAndSafeReplacementValues() {
		assertEquals("name=$player\\path", MessageFormatter.replace("name=%name%", MessageFormatter.values("name", "$player\\path")));
		assertEquals("A/B A/B", MessageFormatter.replace("%name% %name%", MessageFormatter.values("name", "A/B")));
		assertTrue(MessageFormatter.unresolvedExcept("%message%", new HashSet<>(Arrays.asList("message"))).isEmpty());
		assertEquals("hello %unknown%", MessageFormatter.replace("hello %message%", MessageFormatter.values("message", "%unknown%")));
		assertTrue(MessageFormatter.unresolved("legacy %name and %%name%%").contains("%name"));
		assertEquals("legacy ?", MessageFormatter.maskUnresolved("legacy %name"));
	}

	@Test
	public void fixedMessageKeysUsedByCoreExist() throws Exception {
		Configuration bundled;
		try (InputStream stream = getClass().getResourceAsStream("/messages.yml")) {
			bundled = Config.getConfig(stream);
		}
		Path source = Files.exists(Paths.get("src/main/java")) ? Paths.get("src/main/java") : Paths.get("core/src/main/java");
		Pattern reference = Pattern.compile("(?:messages|targetMessages|playerMessages|memberMessages|partyMessages|currentMessages|lang)\\.getString\\(\"([^\"]+)\"\\)");
		try (Stream<Path> files = Files.walk(source)) {
			for (Path file : (Iterable<Path>) files.filter(path -> path.toString().endsWith(".java"))::iterator) {
				Matcher matcher = reference.matcher(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
				while (matcher.find()) assertTrue(file + ": " + matcher.group(1), bundled.get(matcher.group(1)) instanceof String);
			}
		}
	}
}
