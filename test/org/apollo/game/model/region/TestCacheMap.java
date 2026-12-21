package org.apollo.game.model.region;

import static org.apollo.game.model.region.CollisionFlag.*;
import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.util.List;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.fs.parser.StaticObjectDefinitionParser;
import org.apollo.game.model.Direction;
import org.apollo.game.model.Position;
import org.apollo.game.model.def.StaticObjectDefinition;
import org.apollo.game.model.obj.ObjectType;
import org.apollo.game.model.obj.StaticObject;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Loads the whole map from the 377 cache and checks it: every square and
 * object read (the parsers throw on anything they do not expect), and known
 * places flagged as they are in the game. Skipped without the cache in
 * {@code data/fs/377}.
 */
public class TestCacheMap {

	/**
	 * The cache.
	 */
	private static final File CACHE = new File("data/fs/377");

	/**
	 * The regions loaded.
	 */
	private static RegionRepository regions;

	/**
	 * The collision map loaded.
	 */
	private static CollisionMap collision;

	/**
	 * What was loaded.
	 */
	private static MapLoader.Summary summary;

	/**
	 * Loads the map.
	 * @throws Exception If the cache cannot be read.
	 */
	@BeforeAll
	public static void load() throws Exception {
		Assumptions.assumeTrue(CACHE.isDirectory(), "the 377 cache is not in data/fs/377");
		regions = new RegionRepository();
		collision = new CollisionMap(regions);
		try (IndexedFileSystem fs = new IndexedFileSystem(CACHE, true)) {
			StaticObjectDefinition.init(new StaticObjectDefinitionParser(fs).parse());
			summary = new MapLoader(fs, regions, collision).load();
		}
	}

	/**
	 * Tests that the whole map was read.
	 */
	@Test
	public void testEverythingLoaded() {
		assertEquals(14974, StaticObjectDefinition.count());
		assertEquals(660, summary.squares());
		assertEquals(1376518, summary.objects());
		assertEquals(800218, summary.flaggedObjects());
		assertEquals(660, regions.getSquareCount());
		assertEquals(summary.objects(), regions.getRegions().stream().mapToInt(Region::getObjectCount).sum(),
				"every object kept in its region");
	}

	/**
	 * Tests a wall east of Lumbridge's spawn point, flagged on both sides.
	 */
	@Test
	public void testLumbridgeWall() {
		List<StaticObject> objects = regions.get(3226, 3222).getObjects(new Position(3226, 3222));
		assertEquals(1, objects.size());
		assertEquals(ObjectType.STRAIGHT_WALL, objects.get(0).type());
		assertEquals(2, objects.get(0).rotation(), "on the tile's east edge");
		assertEquals(WALL_EAST | PROJECTILE_EAST, collision.getFlags(3226, 3222, 0));
		assertEquals(WALL_WEST | PROJECTILE_WEST, collision.getFlags(3227, 3222, 0) & (WALL_WEST | PROJECTILE_WEST));
		assertFalse(collision.traversable(3226, 3222, 0, Direction.EAST));
		assertFalse(collision.traversable(3227, 3222, 0, Direction.WEST));
	}

	/**
	 * Tests that the same wall stops arrows, both ways.
	 */
	@Test
	public void testLumbridgeWallBlocksSight() {
		assertFalse(collision.hasLineOfSight(3224, 3222, 0, 3229, 3222));
		assertFalse(collision.hasLineOfSight(3229, 3222, 0, 3224, 3222));
		assertTrue(collision.hasLineOfSight(3222, 3222, 0, 3226, 3222), "short of it");
	}

	/**
	 * Tests that the map has walls around Lumbridge that stop walking but not
	 * arrows (fences), and that a shot across one is in sight.
	 */
	@Test
	public void testShootingOverFences() {
		int fences = 0;
		for (int x = 3150; x < 3300; x++) {
			for (int y = 3150; y < 3300; y++) {
				int flags = collision.getFlags(x, y, 0);
				int east = collision.getFlags(x + 1, y, 0);
				if ((flags & WALL_EAST) == 0 || (flags & (PROJECTILE_EAST | PROJECTILE_OCCUPIED)) != 0
						|| (east & (PROJECTILE_WEST | PROJECTILE_OCCUPIED)) != 0) {
					continue;
				}
				fences++;
				assertFalse(collision.traversable(x, y, 0, Direction.EAST), x + "," + y);
				assertTrue(collision.hasLineOfSight(x, y, 0, x + 1, y), x + "," + y);
			}
		}
		assertTrue(fences > 0, "no fences found");
	}

	/**
	 * Tests that the respawn point and the login point are open, and that
	 * the respawn point leads out of the castle grounds.
	 */
	@Test
	public void testLumbridgeSpawn() {
		Position respawn = new Position(3222, 3218);
		assertEquals(0, collision.getFlags(3222, 3218, 0));
		assertEquals(0, collision.getFlags(3222, 3222, 0));
		PathFinder finder = new PathFinder(collision);
		List<Position> path = finder.findTile(respawn, new Position(3212, 3247), false);
		assertNotNull(path, "a path to Lumbridge's general store");
		assertEquals(new Position(3212, 3247), path.get(path.size() - 1));
	}

	/**
	 * Tests that there is nothing outside the map squares the cache has.
	 */
	@Test
	public void testOutsideTheMap() {
		assertNull(regions.get(0, 0));
		assertEquals(NO_MAP, collision.getFlags(0, 0, 0));
	}

}
