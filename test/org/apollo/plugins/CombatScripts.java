package org.apollo.plugins;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.jruby.embed.ScriptingContainer;

/**
 * Loads the combat plugin into a JRuby runtime for tests, without a running
 * game: the game's hooks ({@code on}, {@code schedule}) are replaced by ones
 * that do nothing, so every script but {@code commands.rb} loads.
 */
final class CombatScripts {

	/**
	 * The plugin's directory.
	 */
	static final Path PLUGIN = Path.of("data", "plugins", "combat");

	/**
	 * The scripts loaded, in load order.
	 */
	private static final String[] SCRIPTS = { "config.rb", "state.rb", "styles.rb", "formulas.rb", "equipment.rb",
		"weapons.rb", "rules.rb", "specials.rb", "melee.rb", "death.rb", "combat.rb", "tabs.rb", "recovery.rb" };

	/**
	 * The runtime, once loaded. JRuby's runtime is one per JVM by default, so
	 * the plugin is loaded into it once, for every test class.
	 */
	private static ScriptingContainer ruby;

	/**
	 * Gets a runtime with the plugin loaded.
	 * @return The runtime.
	 * @throws IOException if a script cannot be read.
	 */
	static synchronized ScriptingContainer load() throws IOException {
		if (ruby != null) {
			return ruby;
		}
		ruby = new ScriptingContainer();
		ruby.runScriptlet("java_import 'org.apollo.game.model.EquipmentConstants'");
		ruby.runScriptlet("java_import 'org.apollo.security.PlayerCredentials'");
		ruby.runScriptlet("java_import 'org.apollo.game.model.World'");
		ruby.runScriptlet("def on(*args, &block); end; def schedule(*args, &block); end");
		for (String script : SCRIPTS) {
			try (InputStream is = Files.newInputStream(PLUGIN.resolve(script))) {
				ruby.runScriptlet(is, script);
			}
		}
		return ruby;
	}

	private CombatScripts() {

	}

}
