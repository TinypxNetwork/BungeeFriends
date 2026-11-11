package net.simplyrin.bungeefriends.messages;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import net.md_5.bungee.api.chat.TextComponent;
import net.simplyrin.bungeefriends.utils.PaginationMessage;

public class MessageServiceTest {

	@Rule public TemporaryFolder temporary = new TemporaryFolder();

	private MessageService service(Path folder) {
		Logger logger = Logger.getAnonymousLogger();
		logger.setUseParentHandlers(false);
		return new MessageService(folder.toFile(), logger, () -> true);
	}

	private void write(Path file, String text) throws Exception {
		Files.write(file, text.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	public void generatesFreshTemplateWithoutReadingOrChangingOldLanguageFiles() throws Exception {
		Path folder = temporary.getRoot().toPath();
		Path oldFile = Files.createDirectories(folder.resolve("Language")).resolve("chinese.yml");
		write(oldFile, "No-Permission: old-custom-message\n");
		MessageService messages = service(folder);
		assertEquals(messages.getBuiltIn("No-Permission"), messages.getString("No-Permission"));
		assertEquals("No-Permission: old-custom-message\n", new String(Files.readAllBytes(oldFile), StandardCharsets.UTF_8));
		try (InputStream template = getClass().getResourceAsStream("/messages.yml")) {
			Path expected = temporary.newFile().toPath();
			Files.copy(template, expected, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			assertArrayEquals(Files.readAllBytes(expected), Files.readAllBytes(folder.resolve("messages.yml")));
		}
		assertFalse(Files.exists(folder.resolve("Language/english.yml")));
	}

	@Test
	public void existingFileIsPreservedAndMissingOrEmptyKeysUseBuiltInChinese() throws Exception {
		Path folder = temporary.getRoot().toPath();
		Path file = folder.resolve("messages.yml");
		String text = "No-Permission: '自定义权限提示'\nList:\n  Unknown: ''\n";
		write(file, text);
		MessageService messages = service(folder);
		assertEquals("自定义权限提示", messages.getString("No-Permission"));
		assertEquals("未知", messages.getString("List.Unknown"));
		assertTrue(messages.getString("Console-Only").contains("控制台"));
		assertEquals("&c组队召集暂不可用，请稍后重试。", messages.getString("Warp.External-Unavailable"));
		assertEquals(text, new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
		assertFalse(Files.exists(folder.resolve("Language")));
	}

	@Test
	public void reloadPublishesToExistingReferencesAndRejectsInvalidYaml() throws Exception {
		Path folder = temporary.getRoot().toPath();
		MessageService messages = service(folder);
		MessageService retained = messages;
		Path file = folder.resolve("messages.yml");
		write(file, "Reload:\n  Messages: '新的重载提示'\n");
		assertTrue(messages.reload());
		assertEquals("新的重载提示", retained.getString("Reload.Messages"));
		write(file, "Reload: [unterminated\n");
		assertFalse(messages.reload());
		assertEquals("新的重载提示", retained.getString("Reload.Messages"));
		assertEquals(retained.getBuiltIn("Reload.Messages"), service(folder).getString("Reload.Messages"));
		assertEquals("Reload: [unterminated\n", new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
	}

	@Test
	public void invalidPlaceholdersFallBackBeforeSafeValueReplacement() throws Exception {
		Path folder = temporary.getRoot().toPath();
		write(folder.resolve("messages.yml"), "Cant-Find: '%unknown%'\n");
		MessageService messages = service(folder);
		assertEquals(messages.getBuiltIn("Cant-Find").replace("%name%", "$Alex\\path"),
				messages.format("Cant-Find", "name", "$Alex\\path"));
		assertEquals(messages.format("Cant-Find", "name", "Alex"),
				messages.formatException(new Exception("missing.key"), "Cant-Find", "name", "Alex"));
		assertEquals("hello %unknown%", messages.replace("hello %name%", "name", "%unknown%"));
	}

	@Test
	public void ordersAllowCustomMessagesBlankLinesAndEmptyListsWithChineseFallback() throws Exception {
		Path folder = temporary.getRoot().toPath();
		Path file = folder.resolve("messages.yml");
		write(file, "Custom:\n  Tip: '提示'\nMessage-Order:\n  Friend-Help: ['Custom.Tip', '@blank', 'Help.Add']\n  Party-Help: []\n  Party-List: ['@invalid']\n");
		MessageService messages = service(folder);
		assertEquals(Arrays.asList("Custom.Tip", "@blank", "Help.Add"), messages.getOrder("Friend-Help"));
		assertEquals(Collections.emptyList(), messages.getOrder("Party-Help"));
		assertEquals(Arrays.asList("List.Party-Header", "List.Party-Leader", "List.Party-Moderators", "List.Party-Members"),
				messages.getOrder("Party-List"));
	}

	@Test
	public void globalHyphenSettingIsCheckedWithoutReloadingMessages() {
		AtomicBoolean enabled = new AtomicBoolean(true);
		MessageService messages = new MessageService(temporary.getRoot(), Logger.getAnonymousLogger(), enabled::get);
		assertFalse(messages.getString("Hyphen").isEmpty());
		enabled.set(false);
		assertEquals("", messages.getString("Hyphen"));
	}

	@Test
	public void paginationWithInvalidCustomTokensUsesChineseTemplateAndKeepsNavigation() throws Exception {
		Path folder = temporary.getRoot().toPath();
		write(folder.resolve("messages.yml"), "List:\n  Page: '%invalid%'\nPagination:\n  Next-Hover: '%unknown%'\n");
		MessageService messages = service(folder);
		TextComponent page = PaginationMessage.build(messages, messages.getString("List.Page"), "/friend list ", 1, 2);
		assertTrue(page.toPlainText().contains("好友列表"));
		assertFalse(page.toPlainText().contains("%"));
		net.md_5.bungee.api.chat.BaseComponent button = page.getExtra().stream()
				.flatMap(part -> part.getExtra() == null ? java.util.stream.Stream.of(part) : part.getExtra().stream())
				.filter(part -> part.getClickEvent() != null).findFirst().get();
		assertEquals("/friend list 2", button.getClickEvent().getValue());
		String hover = new TextComponent(button.getHoverEvent().getValue()).toPlainText();
		assertTrue(hover.contains("第 2 页"));
		assertFalse(hover.contains("%"));
	}
}
