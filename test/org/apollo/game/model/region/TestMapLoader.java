package org.apollo.game.model.region;

import static org.apollo.game.model.region.CollisionFlag.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.apollo.game.model.Position;
import org.apollo.game.model.def.StaticObjectDefinition;
import org.apollo.game.model.obj.ObjectType;
import org.apollo.game.model.obj.StaticObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests how the map loader flags terrain and objects, against the client's
 * scene builder: blocked tiles, each object type, solid and non-solid
 * objects, bridges, and objects overhanging a neighbouring map square.
 */
public class TestMapLoader {

	/**
	 * The first tile of the map square the tests use.
	 */
	private static final int BASE_X = 3200, BASE_Y = 3200;

	/**
	 * Object ids: solid, walk-through, solid but not interactive, and a 2 by
	 * 2 solid object.
	 */
	private static final int SOLID = 0, WALKABLE = 1, NOT_INTERACTIVE = 2, BIG = 3;

	/**
	 * The regions.
	 */
	private RegionRepository regions;

	/**
	 * The collision map.
	 */
	private CollisionMap collision;

	/**
	 * The loader.
	 */
	private MapLoader loader;

	/**
	 * Defines the test objects and creates an empty map.
	 */
	@BeforeEach
	public void setUp() {
		StaticObjectDefinition solid = new StaticObjectDefinition(SOLID);
		solid.setInteractive(true);
		StaticObjectDefinition walkable = new StaticObjectDefinition(WALKABLE);
		walkable.setSolid(false);
		walkable.setInteractive(true);
		StaticObjectDefinition notInteractive = new StaticObjectDefinition(NOT_INTERACTIVE);
		StaticObjectDefinition big = new StaticObjectDefinition(BIG);
		big.setWidth(2);
		big.setLength(2);
		big.setImpenetrable(false);
		StaticObjectDefinition.init(new StaticObjectDefinition[] { solid, walkable, notInteractive, big });

		regions = new RegionRepository();
		collision = new CollisionMap(regions);
		loader = new MapLoader(null, regions, collision);
	}

	/**
	 * Makes empty terrain, with some tile settings.
	 * @param baseX The square's first x coordinate.
	 * @param baseY The square's first y coordinate.
	 * @param settings Tiles to set, as plane, x, y, settings.
	 * @return The terrain.
	 */
	private static MapTerrain terrain(int baseX, int baseY, int... settings) {
		byte[] values = new byte[MapTerrain.TILES];
		for (int i = 0; i < settings.length; i += 4) {
			values[MapTerrain.index(settings[i], settings[i + 1], settings[i + 2])] = (byte) settings[i + 3];
		}
		return new MapTerrain(baseX, baseY, values, new int[MapTerrain.TILES], new byte[MapTerrain.TILES],
				new byte[MapTerrain.TILES], new byte[MapTerrain.TILES], new byte[MapTerrain.TILES]);
	}

	/**
	 * Makes an object in the test square.
	 * @param id The id.
	 * @param x The x coordinate within the square.
	 * @param y The y coordinate within the square.
	 * @param plane The plane.
	 * @param type The type.
	 * @param rotation The rotation.
	 * @return The object.
	 */
	private static StaticObject object(int id, int x, int y, int plane, ObjectType type, int rotation) {
		return new StaticObject(id, new Position(BASE_X + x, BASE_Y + y, plane), type, rotation);
	}

	/**
	 * Gets a tile's flags.
	 * @param x The x coordinate within the square.
	 * @param y The y coordinate within the square.
	 * @param plane The plane.
	 * @return The flags.
	 */
	private int flags(int x, int y, int plane) {
		return collision.getFlags(BASE_X + x, BASE_Y + y, plane);
	}

	/**
	 * Tests blocked terrain, and blocked terrain over a bridge.
	 */
	@Test
	public void testTerrain() {
		loader.load(terrain(BASE_X, BASE_Y, 0, 10, 10, MapTerrain.BLOCKED, 1, 20, 20, MapTerrain.BLOCKED | MapTerrain.BRIDGE,
				0, 20, 20, MapTerrain.BLOCKED), List.of());
		assertEquals(FLOOR_BLOCKED, flags(10, 10, 0));
		assertEquals(FLOOR_BLOCKED, flags(20, 20, 0), "plane 1 over a bridge belongs to plane 0");
		assertEquals(0, flags(20, 20, 1));
		assertEquals(0, flags(11, 10, 0));
		assertEquals(1, regions.getSquareCount());
	}

	/**
	 * Tests which object types and definitions are flagged, and how.
	 */
	@Test
	public void testObjectTypes() {
		loader.load(terrain(BASE_X, BASE_Y), List.of(
				object(SOLID, 1, 1, 0, ObjectType.STRAIGHT_WALL, 0),
				object(WALKABLE, 3, 3, 0, ObjectType.STRAIGHT_WALL, 0),
				object(SOLID, 5, 5, 0, ObjectType.INTERACTABLE, 0),
				object(BIG, 7, 7, 0, ObjectType.INTERACTABLE, 0),
				object(SOLID, 10, 10, 0, ObjectType.DIAGONAL_WALL, 0),
				object(SOLID, 12, 12, 0, ObjectType.STRAIGHT_SLOPED_ROOF, 0),
				object(SOLID, 14, 14, 0, ObjectType.GROUND_DECORATION, 0),
				object(NOT_INTERACTIVE, 16, 16, 0, ObjectType.GROUND_DECORATION, 0),
				object(SOLID, 18, 18, 0, ObjectType.STRAIGHT_INSIDE_WALL_DECORATION, 0)));

		assertEquals(WALL_WEST | PROJECTILE_WEST, flags(1, 1, 0), "a solid wall");
		assertEquals(WALL_EAST | PROJECTILE_EAST, flags(0, 1, 0), "and its other side");
		assertEquals(0, flags(3, 3, 0), "a walk-through wall");
		assertEquals(OCCUPIED | PROJECTILE_OCCUPIED, flags(5, 5, 0), "a solid object");
		for (int[] tile : new int[][] { { 7, 7 }, { 8, 7 }, { 7, 8 }, { 8, 8 } }) {
			assertEquals(OCCUPIED, flags(tile[0], tile[1], 0), "a 2 by 2 object you can shoot over");
		}
		assertEquals(OCCUPIED | PROJECTILE_OCCUPIED, flags(10, 10, 0), "a diagonal wall covers its tile");
		assertEquals(OCCUPIED | PROJECTILE_OCCUPIED, flags(12, 12, 0), "a roof covers its tile");
		assertEquals(FLOOR_BLOCKED, flags(14, 14, 0), "interactive ground decoration");
		assertEquals(0, flags(16, 16, 0), "ground decoration that is not interactive");
		assertEquals(0, flags(18, 18, 0), "wall decoration");

		List<StaticObject> stored = regions.get(BASE_X + 7, BASE_Y + 7).getObjects(new Position(BASE_X + 7, BASE_Y + 7));
		assertEquals(List.of(object(BIG, 7, 7, 0, ObjectType.INTERACTABLE, 0)), stored, "objects are kept");

		Region region = regions.get(BASE_X + 7, BASE_Y + 7);
		assertEquals(stored.get(0), region.getObject(BIG, new Position(BASE_X + 7, BASE_Y + 7)));
		assertNull(region.getObject(SOLID, new Position(BASE_X + 7, BASE_Y + 7)), "another object");
		assertNull(region.getObject(BIG, new Position(BASE_X + 6, BASE_Y + 7)), "another tile");
		assertNull(region.getObject(BIG, new Position(BASE_X + 7, BASE_Y + 7, 1)), "another plane");
	}

	/**
	 * Tests bridges: objects on plane 1 over a bridge are flagged on plane 0,
	 * and objects on plane 0 under it are not flagged at all.
	 */
	@Test
	public void testBridge() {
		loader.load(terrain(BASE_X, BASE_Y, 1, 30, 30, MapTerrain.BRIDGE), List.of(
				object(SOLID, 30, 30, 1, ObjectType.STRAIGHT_WALL, 1),
				object(SOLID, 30, 30, 0, ObjectType.INTERACTABLE, 0)));
		assertEquals(WALL_NORTH | PROJECTILE_NORTH, flags(30, 30, 0), "the bridge's railing, on the deck");
		assertEquals(0, flags(30, 30, 1));
		Region region = regions.get(BASE_X + 30, BASE_Y + 30);
		assertEquals(2, region.getObjectCount(), "both objects are kept");
		assertEquals(ObjectType.STRAIGHT_WALL, region.getObjects(new Position(BASE_X + 30, BASE_Y + 30)).get(0).type(),
				"on the plane of whoever crosses the bridge");
		assertEquals(List.of(), region.getObjects(new Position(BASE_X + 30, BASE_Y + 30, 1)));
	}

	/**
	 * Tests an object overhanging a neighbouring map square: its flags land
	 * there if the square is loaded.
	 */
	@Test
	public void testOverhang() {
		loader.loadTerrain(terrain(BASE_X, BASE_Y));
		loader.loadTerrain(terrain(BASE_X + 64, BASE_Y));
		loader.loadObject(MapLoader.bridges(terrain(BASE_X, BASE_Y)), object(BIG, 63, 0, 0, ObjectType.INTERACTABLE, 0));
		assertEquals(OCCUPIED, flags(63, 0, 0));
		assertEquals(OCCUPIED, flags(64, 0, 0), "in the next square");
		assertEquals(OCCUPIED, flags(64, 1, 0));
	}

	/**
	 * Tests that rotating an object swaps its width and length.
	 */
	@Test
	public void testRotatedObject() {
		StaticObjectDefinition wide = new StaticObjectDefinition(0);
		wide.setWidth(3);
		StaticObjectDefinition.init(new StaticObjectDefinition[] { wide });
		loader.load(terrain(BASE_X, BASE_Y), List.of(object(0, 40, 40, 0, ObjectType.INTERACTABLE, 1)));
		assertEquals(OCCUPIED | PROJECTILE_OCCUPIED, flags(40, 42, 0), "3 long once turned");
		assertEquals(0, flags(41, 40, 0), "and 1 wide");
	}

}
