package net.simplyrin.bungeefriends.messages;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Collection;
import java.util.Collections;
import java.util.function.BooleanSupplier;
import java.util.logging.Logger;

import net.md_5.bungee.config.Configuration;
import net.md_5.bungee.config.ConfigurationProvider;
import net.md_5.bungee.config.YamlConfiguration;
import net.simplyrin.bungeefriends.Main;
import net.simplyrin.bungeefriends.utils.MessageFormatter;
import net.simplyrin.bungeefriends.utils.MessageOrder;

/** Shared messages, independent of player data. Reloads publish a complete snapshot. */
public final class MessageService {

	private final File folder;
	private final Logger logger;
	private final BooleanSupplier hyphenEnabled;
	private final Configuration builtIn;
	private volatile Configuration selected;

	public MessageService(Main plugin) {
		this(plugin.getDataFolder(), plugin.getLogger(),
				() -> plugin.getConfigManager().getHyphenConfig().getBoolean("Enable", true));
	}

	MessageService(File folder, Logger logger, BooleanSupplier hyphenEnabled) {
		this.folder = folder;
		this.logger = logger;
		this.hyphenEnabled = hyphenEnabled;
		try (InputStream resource = resource(); Reader reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
			builtIn = provider().load(reader);
		} catch (IOException | RuntimeException error) {
			throw new IllegalStateException("Cannot load bundled messages.yml", error);
		}
		selected = builtIn;
		reload();
		try (InputStream guide = MessageService.class.getResourceAsStream("/message-order.md")) {
			if (guide != null) Files.copy(guide, new File(folder, "Message-Order-Guide.md").toPath(), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException error) {
			logger.warning("Could not write Message-Order-Guide.md: " + error.getMessage());
		}
	}

	/** Keeps the active snapshot when the external file cannot be loaded. */
	public synchronized boolean reload() {
		File file = new File(folder, "messages.yml");
		try {
			Files.createDirectories(folder.toPath());
			if (!file.exists()) {
				try (InputStream template = resource()) {
					Files.copy(template, file.toPath());
				}
			}
			Configuration loaded;
			try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
				loaded = provider().load(reader);
			}
			selected = loaded;
			return true;
		} catch (IOException | RuntimeException error) {
			logger.warning("Could not load messages.yml; keeping active messages: " + error.getMessage());
			return false;
		}
	}

	public String getString(String key) {
		if (key == null || key.isEmpty()) {
			logger.warning("Requested an empty message key");
			return getBuiltIn("No-Permission");
		}
		if ("Hyphen".equals(key) && !hyphenEnabled.getAsBoolean()) return "";
		Object value = selected.get(key);
		if (value instanceof String && !((String) value).isEmpty()) return (String) value;
		String fallback = getBuiltIn(key);
		if (!(builtIn.get(key) instanceof String)) logger.warning("Missing message key: " + key);
		return fallback;
	}

	public String getBuiltIn(String key) {
		Object value = builtIn.get(key);
		return value instanceof String ? (String) value : "";
	}

	public List<String> getOrder(String name) {
		return MessageOrder.resolve(selected, builtIn, name, logger::warning);
	}

	public Collection<String> getSectionKeys(String key) {
		Configuration section = selected.getSection(key);
		return section == null ? Collections.emptySet() : section.getKeys();
	}

	public String format(String key, Object... entries) {
		return format(key, MessageFormatter.values(entries));
	}

	public String format(String key, Map<String, ?> values) {
		String text = getString(key);
		Set<String> allowed = values == null ? null : values.keySet();
		Set<String> unresolved = MessageFormatter.unresolvedExcept(text, allowed);
		if (!unresolved.isEmpty()) {
			logger.warning("Unresolved message placeholders for " + key + ": " + unresolved);
			text = getBuiltIn(key);
			unresolved = MessageFormatter.unresolvedExcept(text, allowed);
			if (!unresolved.isEmpty()) {
				logger.severe("Bundled message still has unresolved placeholders for " + key + ": " + unresolved);
				text = MessageFormatter.maskUnresolved(text);
			}
		}
		return MessageFormatter.replace(text, values);
	}

	public String formatException(Exception error, String fallbackKey, Object... entries) {
		String key = error == null ? null : error.getMessage();
		if (key == null || key.isEmpty() || getString(key).isEmpty()) {
			logger.warning("Invalid message key on exception; using " + fallbackKey);
			key = fallbackKey;
		}
		return format(key, entries);
	}

	public String replace(String template, Object... entries) {
		return MessageFormatter.replace(template, MessageFormatter.values(entries));
	}

	private static ConfigurationProvider provider() {
		return ConfigurationProvider.getProvider(YamlConfiguration.class);
	}

	private static InputStream resource() {
		InputStream stream = MessageService.class.getResourceAsStream("/messages.yml");
		if (stream == null) throw new IllegalStateException("Bundled messages.yml is missing");
		return stream;
	}
}
