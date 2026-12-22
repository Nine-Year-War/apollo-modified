package org.apollo.game.model.region;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.fs.parser.MapIndexParser;
import org.apollo.fs.parser.MapObjectParser;
import org.apollo.fs.parser.MapTerrainParser;
import org.apollo.game.model.Position;
import org.apollo.game.model.def.MapIndex;
import org.apollo.game.model.def.StaticObjectDefinition;
import org.apollo.game.model.obj.ObjectType;
import org.apollo.game.model.obj.StaticObject;

/**
 * Loads the map from the cache into the regions and the collision map, as
 * the client builds its scene (its scene builder's {@code readTiles},
 * {@code readLocs}, {@code addLoc} and {@code applyBlockFlags}), but for the
 * whole map at once:
 * <ol>
 * <li>The terrain of every map square: its regions are created, and blocked
 * tiles are flagged ({@link MapTerrain#BLOCKED}).</li>
 * <li>The objects of every map square: each is stored in its region, and the
 * solid ones are flagged: walls along their edges, diagonal walls, objects
 * and roofs over every tile they cover, and interactive ground decoration
 * over its tile.</li>
 * </ol>
 * Under a bridge ({@link MapTerrain#BRIDGE}), what the cache puts on a plane
 * is flagged on the plane below, and what it puts on plane 0 is not flagged
 * at all. Terrain is loaded first, as in the client, so an object overhanging
 * a neighbouring square always lands on loaded tiles.
 * <p>
 * The client can draw in low detail, which skips some objects (and their
 * collision); the server follows the normal detail, which is authoritative.
 * Object definitions must be loaded first.
 */
public final class MapLoader {

	/**
	 * What a map load found.
	 * @param squares The number of map squares.
	 * @param objects The number of objects.
	 * @param flaggedObjects The number of objects that block walking.
	 */
	public record Summary(int squares, int objects, int flaggedObjects) {

	}

	/**
	 * The indexed file system.
	 */
	private final IndexedFileSystem fs;

	/**
	 * The regions to load into.
	 */
	private final RegionRepository regions;

	/**
	 * The collision map to load into.
	 */
	private final CollisionMap collision;

	/**
	 * Creates the map loader.
	 * @param fs The indexed file system.
	 * @param regions The regions to load into.
	 * @param collision The collision map to load into, which must use the
	 *     same regions.
	 */
	public MapLoader(IndexedFileSystem fs, RegionRepository regions, CollisionMap collision) {
		this.fs = fs;
		this.regions = regions;
		this.collision = collision;
	}

	/**
	 * Loads every map square in the map index.
	 * @return What was loaded.
	 * @throws IOException If a file cannot be read or decoded.
	 */
	public Summary load() throws IOException {
		MapIndex[] squares = new MapIndexParser(fs).parse();
		MapTerrainParser terrainParser = new MapTerrainParser(fs);
		Map<MapIndex, long[]> bridges = new HashMap<>(); // all the objects need of the terrain
		for (MapIndex square : squares) {
			MapTerrain terrain = terrainParser.parse(square);
			loadTerrain(terrain);
			bridges.put(square, bridges(terrain));
		}

		MapObjectParser objectParser = new MapObjectParser(fs);
		int objects = 0;
		int flagged = 0;
		for (MapIndex square : squares) {
			long[] squareBridges = bridges.remove(square);
			for (StaticObject object : objectParser.parse(square)) {
				flagged += loadObject(squareBridges, object) ? 1 : 0;
				objects++;
			}
		}
		regions.getRegions().forEach(Region::trim);
		return new Summary(squares.length, objects, flagged);
	}

	/**
	 * Loads a map square's terrain: creates its regions and flags its
	 * blocked tiles.
	 * @param terrain The terrain.
	 */
	public void loadTerrain(MapTerrain terrain) {
		regions.createSquare(terrain.baseX() / MapTerrain.SIZE, terrain.baseY() / MapTerrain.SIZE);
		for (int plane = 0; plane < MapTerrain.PLANES; plane++) {
			for (int x = 0; x < MapTerrain.SIZE; x++) {
				for (int y = 0; y < MapTerrain.SIZE; y++) {
					if ((terrain.settings(plane, x, y) & MapTerrain.BLOCKED) != 0) {
						int collisionPlane = terrain.isBridge(x, y) ? plane - 1 : plane;
						if (collisionPlane >= 0) {
							collision.blockFloor(terrain.baseX() + x, terrain.baseY() + y, collisionPlane);
						}
					}
				}
			}
		}
	}

	/**
	 * Gets which tiles of a map square are under a bridge.
	 * @param terrain The square's terrain.
	 * @return A bit set: bit y of element x is set if tile (x, y) is.
	 */
	public static long[] bridges(MapTerrain terrain) {
		long[] bridges = new long[MapTerrain.SIZE];
		for (int x = 0; x < MapTerrain.SIZE; x++) {
			for (int y = 0; y < MapTerrain.SIZE; y++) {
				if (terrain.isBridge(x, y)) {
					bridges[x] |= 1L << y;
				}
			}
		}
		return bridges;
	}

	/**
	 * Loads an object: stores it in its region and flags it if it blocks.
	 * Everything on a bridge is a plane lower in the game than in the cache,
	 * where whoever crosses the bridge stands and, as clients do, clicks it.
	 * @param bridges Which tiles of the object's map square are under a bridge
	 *     (see {@link #bridges}).
	 * @param object The object.
	 * @return {@code true} if it was flagged.
	 */
	public boolean loadObject(long[] bridges, StaticObject object) {
		Position position = object.position();
		Region region = regions.get(position);
		if (region == null) {
			throw new IllegalStateException("No region for " + object + ": load its terrain first.");
		}

		int x = position.getX();
		int y = position.getY();
		int plane = position.getHeight();
		if ((bridges[x & (MapTerrain.SIZE - 1)] >>> (y & (MapTerrain.SIZE - 1)) & 1) != 0) {
			plane--;
		}
		if (plane < 0) {
			region.addObject(object); // under the bridge: scenery, in nobody's way
			return false;
		}
		region.addObject(plane == position.getHeight() ? object
				: new StaticObject(object.id(), new Position(x, y, plane), object.type(), object.rotation()));

		StaticObjectDefinition definition = object.getDefinition();
		ObjectType type = object.type();
		int rotation = object.rotation();
		if (type == ObjectType.GROUND_DECORATION) {
			if (definition.isSolid() && definition.isInteractive()) {
				collision.blockFloor(x, y, plane);
				return true;
			}
		} else if (type.isWall()) {
			if (definition.isSolid()) {
				collision.addWall(x, y, plane, type.getValue(), rotation, definition.isImpenetrable());
				return true;
			}
		} else if (type.coversTiles()) {
			if (definition.isSolid()) {
				collision.addObject(x, y, plane, definition.getWidth(), definition.getLength(), rotation,
						definition.isImpenetrable());
				return true;
			}
		}
		return false;
	}

	/**
	 * Loads a map square's terrain and objects, already decoded. For tests
	 * and tools; the server loads the whole map with {@link #load()}.
	 * @param terrain The terrain.
	 * @param objects The objects.
	 */
	public void load(MapTerrain terrain, List<StaticObject> objects) {
		loadTerrain(terrain);
		long[] bridges = bridges(terrain);
		for (StaticObject object : objects) {
			loadObject(bridges, object);
		}
	}

}
