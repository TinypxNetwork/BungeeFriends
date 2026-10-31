package net.simplyrin.bungeefriends.utils;

import java.sql.SQLException;

import lombok.Getter;
import net.md_5.bungee.config.Configuration;
import net.simplyrin.bungeefriends.Main;
import net.simplyrin.bungeefriends.tools.MySQL;
import net.simplyrin.bungeefriends.tools.MySQL.Editor;

/** Owns the MySQL connection. Enabled MySQL must start successfully or plugin startup fails. */
@Getter
public class MySQLManager {
	private final Main plugin;
	private final Configuration config;
	private Editor editor;
	private final boolean debugMode;

	public MySQLManager(Main plugin) {
		this.plugin = plugin;
		this.config = plugin.getConfigManager().getConfig().getSection("MySQL");
		this.debugMode = config.getBoolean("DebugMode");
		if (config.getBoolean("Enable")) {
			MySQL mysql = new MySQL(plugin, config.getString("Username"), config.getString("Password"))
					.setAddress(config.getString("Address"))
					.setDatabase(config.getString("Database"))
					.setTimezone(config.getString("Timezone"))
					.setUseSSL(config.getBoolean("UseSSL"));
			try {
				editor = mysql.connect();
			} catch (SQLException e) {
				throw new IllegalStateException("MySQL startup failed; storage was not switched to YAML", e);
			}
		}
	}

	public void close() {
		if (editor == null) return;
		try {
			editor.getMySQL().disconnect();
		} catch (SQLException e) {
			throw new IllegalStateException("MySQL shutdown failed", e);
		}
	}
}
