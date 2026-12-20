package org.apollo.fs.parser;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.apollo.game.model.def.MapIndex;
import org.apollo.game.model.def.StaticObjectDefinition;
import org.apollo.game.model.obj.ObjectType;
import org.apollo.game.model.obj.StaticObject;
import org.apollo.game.model.region.MapTerrain;
import org.junit.jupiter.api.Test;

/**
 * Tests the map parsers against files built byte for byte as the cache stores
 * them, and the rules the client applies while reading them.
 */
public class TestMapParsers {

	/**
	 * Builds a file.
	 */
	private static final class Bytes {

		/**
		 * The bytes.
		 */
		private final ByteArrayOutputStream out = new ByteArrayOutputStream();

		/**
		 * Writes bytes.
		 * @param values The bytes.
		 * @return This.
		 */
		Bytes p1(int... values) {
			for (int value : values) {
				out.write(value);
			}
			return this;
		}

		/**
		 * Writes a big endian short.
		 * @param value The value.
		 * @return This.
		 */
		Bytes p2(int value) {
			return p1(value >> 8, value & 0xFF);
		}

		/**
		 * Writes a "smart": a byte under 128, else a short plus 32768.
		 * @param value The value.
		 * @return This.
		 */
		Bytes smart(int value) {
			return value < 128 ? p1(value) : p2(value + 32768);
		}

		/**
		 * Writes a newline-terminated string.
		 * @param text The text.
		 * @return This.
		 */
		Bytes string(String text) {
			out.writeBytes(text.getBytes(StandardCharsets.ISO_8859_1));
			return p1(10);
		}

		/**
		 * Gets the bytes written.
		 * @return A buffer of them.
		 */
		ByteBuffer buffer() {
			return ByteBuffer.wrap(out.toByteArray());
		}

	}

	/**
	 * Tests the map index: 7 bytes a square.
	 */
	@Test
	public void testMapIndex() {
		Bytes file = new Bytes().p2(50 << 8 | 50).p2(100).p2(101).p1(1).p2(48 << 8 | 148).p2(7).p2(8).p1(0);
		MapIndex[] squares = MapIndexParser.parse(file.buffer());
		assertEquals(2, squares.length);
		assertEquals(new MapIndex(50, 50, 100, 101, true), squares[0]);
		assertEquals(new MapIndex(48, 148, 7, 8, false), squares[1]);
		assertEquals(3200, squares[0].baseX());
		assertEquals(9472, squares[1].baseY());
	}

	/**
	 * Parses object definitions, each given as its attribute bytes.
	 * @param definitions The definitions.
	 * @return The parsed definitions.
	 * @throws IOException If a definition is rejected.
	 */
	private static StaticObjectDefinition[] definitions(Bytes... definitions) throws IOException {
		Bytes idx = new Bytes().p2(definitions.length);
		Bytes dat = new Bytes().p1(0, 0);
		for (Bytes definition : definitions) {
			byte[] bytes = definition.p1(0).out.toByteArray();
			idx.p2(bytes.length);
			dat.out.writeBytes(bytes);
		}
		return StaticObjectDefinitionParser.parse(idx.buffer(), dat.buffer());
	}

	/**
	 * Tests object definitions: the attributes the server keeps, the client's
	 * defaults, and how it decides an object is interactive.
	 * @throws IOException never.
	 */
	@Test
	public void testObjectDefinitions() throws IOException {
		StaticObjectDefinition[] defs = definitions(
				// a door: models of type 0, a name, an option, 1 by 1
				new Bytes().p1(1, 1).p2(1234).p1(0).p1(2).string("Door").p1(30).string("Open"),
				// a table: 2 by 3, models of type 10, no options
				new Bytes().p1(1, 1).p2(99).p1(10).p1(14, 2, 15, 3),
				// a wall: models of type 0, no options, so not interactive
				new Bytes().p1(1, 2).p2(5).p1(0).p2(6).p1(2),
				// models without types, walkable and see-through
				new Bytes().p1(5, 1).p2(77).p1(17, 18),
				// says outright it is not interactive, though it has an option
				new Bytes().p1(19, 0).p1(30).string("Search"),
				// decorative: never solid; an option set to "hidden" still counts
				new Bytes().p1(1, 1).p2(1).p1(0).p1(74).p1(31).string("hidden"),
				// every other attribute code, which must be read past
				new Bytes().p1(3).string("A test.").p1(21, 22, 23).p1(24).p2(65535).p1(28, 16).p1(29, 1).p1(39, 2)
						.p1(40, 1).p2(1).p2(2).p1(60).p2(3).p1(62, 64).p1(65).p2(128).p1(66).p2(128).p1(67).p2(128)
						.p1(68).p2(4).p1(69, 5).p1(70).p2(1).p1(71).p2(2).p1(72).p2(3).p1(73).p1(75, 1)
						.p1(77).p2(1).p2(2).p1(1).p2(10).p2(11));

		assertEquals("Door", defs[0].getName());
		assertEquals("Open", defs[0].getOption(0));
		assertTrue(defs[0].isInteractive(), "an option makes it interactive");
		assertTrue(defs[0].isSolid() && defs[0].isImpenetrable(), "solid by default");
		assertEquals(1, defs[0].getWidth());

		assertEquals(2, defs[1].getWidth());
		assertEquals(3, defs[1].getLength());
		assertTrue(defs[1].isInteractive(), "a first model of type 10 makes it interactive");

		assertFalse(defs[2].isInteractive(), "models of other types, no options");

		assertFalse(defs[3].isSolid());
		assertFalse(defs[3].isImpenetrable());
		assertTrue(defs[3].isInteractive(), "models without types count as type 10");

		assertFalse(defs[4].isInteractive(), "code 19 decides");

		assertFalse(defs[5].isSolid(), "decorative objects are never solid");
		assertFalse(defs[5].isImpenetrable());
		assertNull(defs[5].getOption(1), "\"hidden\" options are none");
		assertTrue(defs[5].isInteractive(), "but count as having options, as in the client");

		assertEquals("A test.", defs[6].getDescription());
		assertEquals(5, defs[6].getInteractionSides());
		assertEquals(6, defs[6].getId());
	}

	/**
	 * Tests that an unknown attribute code is refused, not skipped.
	 */
	@Test
	public void testUnknownCode() {
		IOException e = assertThrows(IOException.class, () -> definitions(new Bytes().p1(99)));
		assertTrue(e.getMessage().contains("99"));
	}

	/**
	 * Builds a terrain file: every tile has a generated height except those
	 * given.
	 * @param special The tile to give opcodes, as plane, x, y.
	 * @param opcodes The tile's opcodes, ending with its height.
	 * @return The file.
	 */
	private static ByteBuffer terrain(int[] special, int... opcodes) {
		Bytes file = new Bytes();
		for (int plane = 0; plane < 4; plane++) {
			for (int x = 0; x < 64; x++) {
				for (int y = 0; y < 64; y++) {
					if (plane == special[0] && x == special[1] && y == special[2]) {
						file.p1(opcodes);
					} else {
						file.p1(0);
					}
				}
			}
		}
		return file.buffer();
	}

	/**
	 * Tests terrain: settings, overlays, underlays and heights.
	 * @throws IOException never.
	 */
	@Test
	public void testTerrain() throws IOException {
		// on plane 1: an overlay (id 7, shape 2, rotation 1: opcode 2 + 2 * 4 + 1),
		// settings 2 (a bridge), an underlay of 4, then a height of 30
		MapTerrain terrain = MapTerrainParser.parse(3200, 3200, terrain(new int[] { 1, 5, 6 }, 11, 7, 51, 85, 1, 30));
		assertEquals(MapTerrain.BRIDGE, terrain.settings(1, 5, 6));
		assertTrue(terrain.isBridge(5, 6));
		assertFalse(terrain.isBridge(5, 7));
		assertEquals(7, terrain.overlays()[MapTerrain.index(1, 5, 6)]);
		assertEquals(2, terrain.overlayShapes()[MapTerrain.index(1, 5, 6)]);
		assertEquals(1, terrain.overlayRotations()[MapTerrain.index(1, 5, 6)]);
		assertEquals(4, terrain.underlays()[MapTerrain.index(1, 5, 6)]);
		assertEquals(terrain.height(0, 5, 6) - 30 * 8, terrain.height(1, 5, 6), "relative to the plane below");
		assertEquals(terrain.height(0, 5, 7) - 240, terrain.height(1, 5, 7), "a generated upper height");
		for (int x = 0; x < 64; x++) {
			int height = -terrain.height(0, x, 0) / 8;
			assertTrue(height >= 10 && height <= 60, "a generated height is 10 to 60: " + height);
		}

		MapTerrain blocked = MapTerrainParser.parse(3200, 3200, terrain(new int[] { 0, 0, 0 }, 50, 1, 1));
		assertEquals(MapTerrain.BLOCKED, blocked.settings(0, 0, 0));
		assertEquals(0, blocked.height(0, 0, 0), "a height of 1 means 0");

		ByteBuffer extra = ByteBuffer.allocate(4 * 64 * 64 + 1);
		assertThrows(IOException.class, () -> MapTerrainParser.parse(3200, 3200, extra), "bytes after the last tile");
	}

	/**
	 * Tests objects: ids and positions as increasing deltas, smart numbers of
	 * both sizes, and the type and rotation byte.
	 */
	@Test
	public void testObjects() {
		int packedA = 1 << 12 | 5 << 6 | 6; // plane 1, x 5, y 6
		int packedB = 63 << 6 | 63; // plane 0, x 63, y 63
		Bytes file = new Bytes()
				.smart(1 + 1)   // id 1 (from -1)
				.smart(packedA + 1).p1(10 << 2 | 3) // an interactable, rotation 3
				.smart(0)
				.smart(300)     // id 301, a two-byte smart
				.smart(packedB + 1).p1(0 << 2 | 1) // a straight wall, rotation 1
				.smart(0)
				.smart(0);
		List<StaticObject> objects = MapObjectParser.parse(3200, 3264, file.buffer());
		assertEquals(2, objects.size());
		StaticObject a = objects.get(0);
		assertEquals(1, a.id());
		assertEquals(3205, a.position().getX());
		assertEquals(3270, a.position().getY());
		assertEquals(1, a.position().getHeight());
		assertEquals(ObjectType.INTERACTABLE, a.type());
		assertEquals(3, a.rotation());
		StaticObject b = objects.get(1);
		assertEquals(301, b.id());
		assertEquals(3263, b.position().getX());
		assertEquals(3327, b.position().getY());
		assertEquals(ObjectType.STRAIGHT_WALL, b.type());
		assertEquals(1, b.rotation());
	}

}
