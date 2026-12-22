package org.apollo.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.fs.archive.Archive;
import org.apollo.tools.InterfaceDumper;
import org.apollo.tools.InterfaceDumper.Component;
import org.jruby.embed.ScriptingContainer;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Checks the ids the combat and prayer plugins send to clients against the
 * cache the client runs, the 377 cache in {@code data/fs/377}: the client
 * looks up every animation and graphic it is sent in arrays of what its cache
 * holds, so an id past the end breaks it. Also checks the prayer tab's
 * buttons and configs. Skipped without the cache.
 */
public class TestClientIds {

	/**
	 * The client's cache.
	 */
	private static final File CACHE = new File("data/fs/377");

	/**
	 * The Ruby runtime holding the plugins.
	 */
	private static ScriptingContainer ruby;

	/**
	 * The number of animations (seq) and graphics (spotanim) the cache has.
	 */
	private static int animations, graphics;

	/**
	 * Reads the counts and loads the plugins.
	 * @throws Exception if the cache cannot be read.
	 */
	@BeforeAll
	public static void load() throws Exception {
		Assumptions.assumeTrue(CACHE.isDirectory(), "the 377 cache is not in data/fs/377");
		try (IndexedFileSystem fs = new IndexedFileSystem(CACHE, true)) {
			Archive config = Archive.decode(fs.getFile(0, 2));
			animations = count(config, "seq.dat");
			graphics = count(config, "spotanim.dat");
		}
		ruby = CombatScripts.load();
	}

	/**
	 * Gets the number of definitions in a config file: its first short.
	 * @param config The config archive.
	 * @param name The file's name.
	 * @return The count.
	 * @throws Exception if it cannot be read.
	 */
	private static int count(Archive config, String name) throws Exception {
		ByteBuffer buffer = config.getEntry(name).getBuffer().duplicate();
		return buffer.getShort() & 0xFFFF;
	}

	/**
	 * Evaluates a Ruby expression giving a list of ids.
	 * @param script The expression.
	 * @return The ids.
	 */
	@SuppressWarnings("unchecked")
	private static List<Long> ids(String script) {
		return ((List<Object>) ruby.runScriptlet("(" + script + ").compact.uniq.sort")).stream()
				.map(id -> ((Number) id).longValue()).toList();
	}

	/**
	 * Tests every graphic: ammo draws and projectiles, specials' graphics,
	 * Redemption's and Retribution's, and every spell's (cast, missile,
	 * impact) and the splash.
	 */
	@Test
	public void testGraphics() {
		List<Long> ids = ids("Combat::Ammo::TYPES.flat_map { |t| [t.draw, t.projectile] } + "
				+ "Combat::Specials::BY_ITEM.values.flat_map { |s| [s.graphic&.first, s.target_graphic&.first, s.projectile] } + "
				+ "[Prayer::REDEMPTION_GRAPHIC, Prayer::RETRIBUTION_GRAPHIC] + "
				+ "(Magic::Spells::ALL + [Magic::Spells::CHARGE]).flat_map { |s| [s.cast_graphic&.first, s.missile&.graphic, "
				+ "s.impact&.first] } + [Combat::Magic::SPLASH.first]");
		assertTrue(ids.size() > 150);
		for (long id : ids) {
			assertTrue(id < graphics, "graphic " + id + " is not in the cache (" + graphics + ")");
		}
	}

	/**
	 * Tests every animation: weapons' attacks, blocks and movement, the
	 * specials, death, the prayer plugin's and every spell's.
	 */
	@Test
	public void testAnimations() {
		String movement = "->(m) { m ? [m.stand, m.stand_turn, m.walk, m.turn180, m.turn90_clockwise, "
				+ "m.turn90_counter_clockwise, m.run] : [] }";
		List<Long> ids = ids("m = " + movement + "; "
				+ "Combat::Weapons::CLASSES.values.flat_map { |c| c.stances.map(&:animation) + [c.block_animation] + m.(c.movement) } + "
				+ "Combat::Weapons::RULES.flat_map { |r| o = r.overrides; [o[:attack_animation], *o[:attack_animations], "
				+ "o[:block_animation], *m.(o[:movement])] } + "
				+ "Combat::Specials::BY_ITEM.values.map(&:animation) + "
				+ "[Combat::DEATH_ANIMATION, Combat::SHIELD_BLOCK_ANIMATION, Prayer::Bones::BURY_ANIMATION, "
				+ "Prayer::Altars::PRAY_ANIMATION] + (Magic::Spells::ALL + [Magic::Spells::CHARGE]).map(&:animation)");
		assertTrue(ids.size() > 50);
		for (long id : ids) {
			assertTrue(id < animations, "animation " + id + " is not in the cache (" + animations + ")");
		}
	}

	/**
	 * Tests the prayer book against the prayer tab: each prayer's button is
	 * on the tab and lights by the prayer's config, and the tab has no
	 * prayer buttons the book lacks.
	 * @throws Exception if the cache cannot be read.
	 */
	@Test
	public void testPrayerTab() throws Exception {
		Map<Integer, Component> components = InterfaceDumper.load(CACHE).stream().filter(Objects::nonNull)
				.collect(Collectors.toMap(Component::id, component -> component, (a, b) -> a));
		@SuppressWarnings("unchecked")
		List<List<Object>> book = (List<List<Object>>) ruby.runScriptlet("Prayer::BOOK.map { |p| [p.button, p.config] }");
		for (List<Object> prayer : book) {
			int button = ((Number) prayer.get(0)).intValue();
			int config = ((Number) prayer.get(1)).intValue();
			Component component = components.get(button);
			assertNotNull(component, "button " + button);
			assertEquals(5608, component.parent());
			assertEquals(4, component.optionType(), "a toggle button");
			assertEquals(List.of(5, config, 0), List.of(component.scripts()[0][0], component.scripts()[0][1],
					component.scripts()[0][2]), "button " + button + " reads config " + config);
		}
		long toggles = components.values().stream()
				.filter(component -> component.parent() == 5608 && component.optionType() == 4).count();
		assertEquals(book.size(), toggles, "every prayer button on the tab");
	}

}
