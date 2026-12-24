package org.apollo.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.fs.archive.Archive;
import org.apollo.fs.parser.ItemDefinitionParser;
import org.apollo.game.model.def.ItemDefinition;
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
				+ "s.impact&.first] } + [Combat::Magic::SPLASH.first] + Magic::Utility::ALL.map { |s| s.graphic&.first } + "
				+ "[Magic::TelekineticGrab::MISSILE, Magic::TelekineticGrab::IMPACT] + "
				+ "[Magic::Teleports::MODERN, Magic::Teleports::ANCIENT, Magic::Teleports::TELEOTHER].map { |t| t.graphic.id }");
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
				+ "Prayer::Altars::PRAY_ANIMATION] + (Magic::Spells::ALL + [Magic::Spells::CHARGE] + Magic::Utility::ALL).map(&:animation) + "
				+ "[Combat::Antipoison::DRINK_ANIMATION] + [Magic::Teleports::MODERN, Magic::Teleports::ANCIENT, "
				+ "Magic::Teleports::TELEOTHER].flat_map { |t| [t.animation, t.landing] }");
		assertTrue(ids.size() > 50);
		for (long id : ids) {
			assertTrue(id < animations, "animation " + id + " is not in the cache (" + animations + ")");
		}
	}

	/**
	 * Tests the interfaces that are opened: the Wilderness's level overlays and
	 * warning, with its question's texts and buttons, and Teleother's window
	 * with its own.
	 * @throws Exception if the cache cannot be read.
	 */
	@Test
	public void testInterfaces() throws Exception {
		Map<Integer, Component> components = InterfaceDumper.load(CACHE).stream().filter(Objects::nonNull)
				.collect(Collectors.toMap(Component::id, component -> component, (a, b) -> a));
		for (long id : ids("[Wilderness::SURFACE_OVERLAY, Wilderness::DUNGEONS_OVERLAY, Wilderness::Warning::WINDOW, "
				+ "Wilderness::Warning::QUESTION, Magic::Teleother::WINDOW]")) {
			assertNotNull(components.get((int) id), "interface " + id);
		}
		for (long id : ids("[Magic::Teleother::CASTER_TEXT, Magic::Teleother::PLACE_TEXT, Magic::Teleother::ACCEPT_BUTTON, "
				+ "Magic::Teleother::DECLINE_BUTTON]")) {
			assertNotNull(components.get((int) id), "component " + id);
			assertEquals(12468, components.get((int) id).parent(), "component " + id);
		}
		long window = ids("[Wilderness::Warning::WINDOW]").get(0), question = ids("[Wilderness::Warning::QUESTION]").get(0);
		assertTrue(components.values().stream().anyMatch(component -> component.parent() == window
				&& component.text().contains("you will enter the") && component.text().contains("wilderness")));
		assertEquals("Select an Option", components.get(ids("[Wilderness::Warning::TITLE]").get(0).intValue()).text());
		for (long id : ids("Wilderness::Warning::ANSWERS.keys")) {
			assertEquals(question, components.get((int) id).parent(), "component " + id);
			assertEquals(1, components.get((int) id).optionType(), "a button: " + id);
		}
	}

	/**
	 * Tests that the title of the Wilderness's question fits between the
	 * swords shown either side of it, measured in the widest of the client's
	 * fonts.
	 * @throws Exception if the cache cannot be read.
	 */
	@Test
	public void testQuestionTitleFits() throws Exception {
		String title = (String) ruby.runScriptlet("Wilderness::Warning::TITLE_TEXT");
		int textWidth = 0, swordWidth;
		try (IndexedFileSystem fs = new IndexedFileSystem(CACHE, true)) {
			Archive fonts = Archive.decode(fs.getFile(0, 1));
			for (String font : List.of("p11_full", "p12_full", "b12_full", "q8_full")) {
				ByteBuffer index = images(fonts, font);
				int[] widths = new int[256];
				for (int i = 0; i < widths.length; i++) {
					index.getShort(); // offsets
					widths[i] = index.getShort() + 2; // and at most two between letters
					index.getShort(); // height
					index.get(); // order
				}
				widths[' '] = Math.max(widths['i'], widths['I']);
				textWidth = Math.max(textWidth, title.chars().map(letter -> widths[letter]).sum());
			}
			ByteBuffer swords = images(Archive.decode(fs.getFile(0, 4)), "sworddecor");
			swords.getShort();
			swordWidth = swords.getShort();
		}
		List<Component> components = InterfaceDumper.load(CACHE);
		Component question = components.get(ids("[Wilderness::Warning::QUESTION]").get(0).intValue());
		int shown = ids("[Wilderness::Warning::WIDE_SWORDS]").get(0).intValue();
		int narrow = ids("[Wilderness::Warning::NARROW_SWORDS]").get(0).intValue();
		assertTrue(components.get(shown).hidden() && !components.get(narrow).hidden(), "as the client starts out");
		assertTrue(List.of(question.id()).containsAll(List.of(components.get(shown).parent(), components.get(narrow).parent())));
		int[][] swords = components.get(shown).positions();
		int space = swords[1][0] - swords[0][0] - swordWidth;
		assertTrue(textWidth < space, title + ": " + textWidth + " of " + space);
	}

	/**
	 * Finds the sizes of a file's images in an archive.
	 * @param archive The archive.
	 * @param name The file's name.
	 * @return The archive's index, at the file's first image.
	 * @throws Exception if there is no such file.
	 */
	private static ByteBuffer images(Archive archive, String name) throws Exception {
		ByteBuffer index = archive.getEntry("index.dat").getBuffer().duplicate();
		index.position((archive.getEntry(name + ".dat").getBuffer().duplicate().getShort() & 0xFFFF) + 4);
		int colours = index.get() & 0xFF;
		index.position(index.position() + 3 * Math.max(colours - 1, 0));
		return index;
	}

	/**
	 * Tests the items that are named by id against the cache's names: the
	 * poison marks on ammo, antipoisons and their doses, and what superheating
	 * and enchanting take and make.
	 * @throws Exception if the cache cannot be read.
	 */
	@Test
	public void testItemNames() throws Exception {
		ItemDefinition[] items;
		try (IndexedFileSystem fs = new IndexedFileSystem(CACHE, true)) {
			items = new ItemDefinitionParser(fs).parse();
		}
		@SuppressWarnings("unchecked")
		List<List<Object>> expected = (List<List<Object>>) ruby.runScriptlet("""
				Combat::Ammo::POISON.map { |id, mark| [id, "(#{mark})"] } +
				Combat::Antipoison::POTIONS.flat_map { |p| p.doses.each_with_index.map { |id, i| [id, "(#{4 - i})"] } } +
				[[Combat::Antipoison::EMPTY_VIAL, 'vial'], [Magic::Items::BONES, 'bones'], [Magic::Items::COINS, 'coins'],
				 [Magic::Items::GOLDSMITH_GAUNTLETS, 'goldsmith gauntlet'], [Magic::Utility::BANANA, 'banana'],
				 [Magic::Utility::PEACH, 'peach'], [Magic::Utility::UNPOWERED_ORB, 'unpowered orb'],
				 [571, 'water orb'], [575, 'earth orb'], [569, 'fire orb'], [573, 'air orb']] +
				Magic::Items::SMELTINGS.zip(%w[bronze steel iron silver gold mithril adamantite runite]).flat_map { |s, metal|
				  ores = { 'bronze' => ['copper ore', 'tin ore'], 'steel' => ['iron ore', 'coal'], 'iron' => ['iron ore'],
				           'silver' => ['silver ore'], 'gold' => ['gold ore'] }.fetch(metal, ["#{metal} ore", 'coal'])
				  [[s.bar, "#{metal} bar"]] + s.ores.map(&:first).zip(ores)
				} +
				%w[sapphire emerald ruby diamond dragon onyx].zip(Magic::Utility::ENCHANTMENTS).flat_map { |gem, e|
				  e[3].keys.map { |id| [id, gem] }
				} +
				{ 2550 => 'ring of recoil', 1727 => 'amulet of magic', 3853 => 'games necklace', 2552 => 'ring of dueling',
				  1729 => 'amulet of defence', 5521 => 'binding necklace', 2568 => 'ring of forging', 1725 => 'amulet of strength',
				  2570 => 'ring of life', 1731 => 'amulet of power', 2572 => 'ring of wealth', 1704 => 'amulet of glory',
				  6583 => 'ring of stone', 6585 => 'amulet of fury' }.to_a
				""");
		assertTrue(expected.size() > 80);
		List<String> wrong = new ArrayList<>();
		for (List<Object> item : expected) {
			int id = ((Number) item.get(0)).intValue();
			String name = String.valueOf(items[id].getName()).toLowerCase();
			if (!name.contains(item.get(1).toString())) {
				wrong.add(id + " is " + name + ", not " + item.get(1));
			}
		}
		assertEquals(List.of(), wrong);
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
