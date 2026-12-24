package org.apollo.plugins;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.jruby.embed.ScriptingContainer;

/**
 * Loads the combat plugin, and the areas, prayer and magic plugins it needs,
 * into a JRuby runtime for tests, without a running game: the hooks of
 * {@code bootstrap.rb} ({@code on}, {@code schedule}) are replaced by ones that
 * do nothing, so every script but the {@code commands.rb} files loads. The
 * tasks landing hits in flight and hurting the poisoned are scheduled in the
 * world by hand, and player combat is allowed everywhere: most tests fight in
 * Lumbridge. (Those of where it is allowed turn that off, and
 * {@code TestServer} and {@code TestServerPlugins} play with the plugins as
 * they are installed.) The other tasks the scripts schedule as they load are
 * in {@code $scheduled}, each as its arguments and its block, for a test that
 * needs them.
 */
final class CombatScripts {

	/**
	 * What every plugin is loaded after.
	 */
	private static final Path BOOTSTRAP = Path.of("data", "plugins", "bootstrap.rb");

	/**
	 * The plugin's directory.
	 */
	static final Path PLUGIN = Path.of("data", "plugins", "combat");

	/**
	 * The areas plugin's directory, and its scripts in load order.
	 */
	private static final Path AREAS_PLUGIN = Path.of("data", "plugins", "areas");

	/**
	 * See {@link #AREAS_PLUGIN}.
	 */
	private static final String[] AREAS_SCRIPTS = { "areas.rb", "wilderness.rb", "wilderness_warning.rb" };

	/**
	 * The prayer plugin's directory.
	 */
	static final Path PRAYER_PLUGIN = Path.of("data", "plugins", "prayer");

	/**
	 * The prayer plugin's scripts, in load order.
	 */
	private static final String[] PRAYER_SCRIPTS = { "prayers.rb", "prayer.rb", "bones.rb", "altars.rb" };

	/**
	 * The magic plugin's directory.
	 */
	static final Path MAGIC_PLUGIN = Path.of("data", "plugins", "magic");

	/**
	 * The magic plugin's scripts, in load order (not commands.rb, which needs
	 * the game's command rights).
	 */
	private static final String[] MAGIC_SCRIPTS = { "runes.rb", "spells.rb", "spellbooks.rb", "casting.rb",
		"utility.rb", "teleports.rb", "teleother.rb", "items.rb", "telekinetic_grab.rb", "orbs.rb", "altar.rb" };

	/**
	 * The scripts loaded, in load order.
	 */
	private static final String[] SCRIPTS = { "config.rb", "state.rb", "styles.rb", "formulas.rb", "equipment.rb",
		"ammo.rb", "weapons.rb", "rules.rb", "specials.rb", "chase.rb", "melee.rb", "ranged.rb", "magic.rb", "skulls.rb",
		"drops.rb", "poison.rb", "death.rb", "hits.rb", "combat.rb", "attack_option.rb", "tabs.rb", "autocast.rb", "antipoison.rb",
		"recovery.rb" };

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
		run(BOOTSTRAP);
		ruby.runScriptlet("def on(*args, &block); end; $scheduled = []; "
				+ "def schedule(*args, &block) = ($scheduled << [args, block] if block)");
		for (String script : AREAS_SCRIPTS) {
			run(AREAS_PLUGIN.resolve(script));
		}
		for (String script : PRAYER_SCRIPTS) {
			run(PRAYER_PLUGIN.resolve(script));
		}
		for (String script : MAGIC_SCRIPTS) {
			run(MAGIC_PLUGIN.resolve(script));
		}
		for (String script : SCRIPTS) {
			run(PLUGIN.resolve(script));
		}
		ruby.runScriptlet("def schedule(*args, &block); end");
		ruby.runScriptlet("World.world.schedule(Combat::Hits::Lander.new)");
		ruby.runScriptlet("World.world.schedule(Combat::Poison::Ticker.new)");
		ruby.runScriptlet("Combat.pvp_everywhere = true");
		return ruby;
	}

	/**
	 * Runs a script.
	 * @param script The script's path.
	 * @throws IOException if it cannot be read.
	 */
	private static void run(Path script) throws IOException {
		try (InputStream is = Files.newInputStream(script)) {
			ruby.runScriptlet(is, script.getFileName().toString());
		}
	}

	private CombatScripts() {

	}

}
