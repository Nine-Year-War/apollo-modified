package org.apollo.fs.parser;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.util.Arrays;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.game.model.def.ItemDefinition;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Tests the item definition parser against the caches in {@code data/fs}.
 * Items with lighting values (codes 113 and 114, one byte each, as the
 * client reads them) once lost every field after them, their names among
 * them: every rune, for one.
 */
public class TestItemDefinitionParser {

	/**
	 * Parses a cache's item definitions.
	 * @param revision The cache's revision.
	 * @return The definitions.
	 * @throws Exception if the cache cannot be read.
	 */
	private static ItemDefinition[] parse(int revision) throws Exception {
		File cache = new File("data/fs/" + revision);
		Assumptions.assumeTrue(cache.isDirectory(), "the " + revision + " cache is not in " + cache);
		try (IndexedFileSystem fs = new IndexedFileSystem(cache, true)) {
			return new ItemDefinitionParser(fs).parse();
		}
	}

	/**
	 * Tests the 377 cache (the client's): runes, combination runes and others
	 * with lighting values keep their names and other fields.
	 * @throws Exception if the cache cannot be read.
	 */
	@Test
	public void testLightingCodes377() throws Exception {
		ItemDefinition[] items = parse(377);
		assertEquals("Fire rune", items[554].getName());
		assertEquals("Soul rune", items[566].getName());
		assertTrue(items[566].isMembersOnly(), "read past the lighting codes");
		assertEquals("Steam rune", items[4694].getName());
		assertEquals("Lava rune", items[4699].getName());
		assertEquals("Saradomin brew(4)", items[6685].getName());
		assertTrue(items[554].isStackable());
		assertEquals("Staff of air", items[1381].getName());
	}

	/**
	 * Tests the 317 cache: every item that is not a note has a name.
	 * @throws Exception if the cache cannot be read.
	 */
	@Test
	public void testEveryItemNamed317() throws Exception {
		ItemDefinition[] items = parse(317);
		assertEquals("Mind rune", items[558].getName());
		assertEquals(0, Arrays.stream(items).filter(item -> !item.isNote() && item.getName() == null).count());
	}

}
