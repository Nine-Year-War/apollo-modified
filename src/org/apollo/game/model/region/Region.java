package org.apollo.game.model.region;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.apollo.game.model.Position;
import org.apollo.game.model.obj.ObjectType;
import org.apollo.game.model.obj.StaticObject;

/**
 * An 8 by 8 area of the map, on all planes: the collision flags of its tiles,
 * the objects placed on them and the items lying on them. It is the client's
 * zone: the area its zone packets address, 13 by 13 of which make up the map
 * it has loaded.
 * <p>
 * Built for a whole map with 2000 players on it: a plane's flags are only
 * allocated once one of its tiles has a flag (most upper planes have none),
 * objects are kept packed, one {@code int} each, and only turned into
 * {@link StaticObject}s when asked for, and the list of ground items only
 * exists while there are some. Ground items are placed and taken away by
 * {@link GroundItems}, never directly.
 * @author Graham
 */
public final class Region {

	/**
	 * The width and length of a region, in tiles.
	 */
	public static final int REGION_SIZE = 8;

	/**
	 * The number of planes.
	 */
	public static final int PLANES = 4;

	/**
	 * An empty array of packed objects.
	 */
	private static final int[] NO_OBJECTS = new int[0];

	/**
	 * The region's coordinates.
	 */
	private final RegionCoordinates coordinates;

	/**
	 * Each plane's collision flags, indexed by {@code x * REGION_SIZE + y},
	 * or null if no tile on the plane has a flag.
	 */
	private final int[][] flags = new int[PLANES][];

	/**
	 * The objects, packed (see {@link #pack}).
	 */
	private int[] objects = NO_OBJECTS;

	/**
	 * The number of objects.
	 */
	private int objectCount;

	/**
	 * The items on the ground, oldest first, or null while there are none.
	 */
	private List<GroundItem> groundItems;

	/**
	 * Whether an item has ever lain here: until one has, no client can have
	 * one here to be told about.
	 */
	private boolean hadGroundItems;

	/**
	 * Creates a region.
	 * @param coordinates The region's coordinates.
	 */
	public Region(RegionCoordinates coordinates) {
		this.coordinates = coordinates;
	}

	/**
	 * Gets the region's coordinates.
	 * @return The coordinates.
	 */
	public RegionCoordinates getCoordinates() {
		return coordinates;
	}

	/**
	 * Gets a tile's collision flags.
	 * @param x The tile's x coordinate within the region, 0 to 7.
	 * @param y The tile's y coordinate within the region, 0 to 7.
	 * @param plane The plane.
	 * @return The flags (see {@link CollisionFlag}).
	 */
	public int getFlags(int x, int y, int plane) {
		int[] tiles = flags[plane];
		return tiles == null ? 0 : tiles[x * REGION_SIZE + y];
	}

	/**
	 * Adds collision flags to a tile.
	 * @param x The tile's x coordinate within the region.
	 * @param y The tile's y coordinate within the region.
	 * @param plane The plane.
	 * @param flags The flags to add.
	 */
	void addFlags(int x, int y, int plane, int flags) {
		int[] tiles = this.flags[plane];
		if (tiles == null) {
			tiles = this.flags[plane] = new int[REGION_SIZE * REGION_SIZE];
		}
		tiles[x * REGION_SIZE + y] |= flags;
	}

	/**
	 * Removes collision flags from a tile.
	 * @param x The tile's x coordinate within the region.
	 * @param y The tile's y coordinate within the region.
	 * @param plane The plane.
	 * @param flags The flags to remove.
	 */
	void removeFlags(int x, int y, int plane, int flags) {
		int[] tiles = this.flags[plane];
		if (tiles != null) {
			tiles[x * REGION_SIZE + y] &= ~flags;
		}
	}

	/**
	 * Adds an object.
	 * @param object The object, which must stand in this region.
	 */
	void addObject(StaticObject object) {
		if (objectCount == objects.length) {
			objects = Arrays.copyOf(objects, Math.max(4, objectCount * 2));
		}
		objects[objectCount++] = pack(object);
	}

	/**
	 * Fits the objects' storage to their number, once a map is loaded.
	 */
	void trim() {
		if (objects.length != objectCount) {
			objects = objectCount == 0 ? NO_OBJECTS : Arrays.copyOf(objects, objectCount);
		}
	}

	/**
	 * Gets the number of objects.
	 * @return The number of objects.
	 */
	public int getObjectCount() {
		return objectCount;
	}

	/**
	 * Gets every object in the region.
	 * @return The objects.
	 */
	public List<StaticObject> getObjects() {
		List<StaticObject> list = new ArrayList<>(objectCount);
		for (int i = 0; i < objectCount; i++) {
			list.add(unpack(objects[i]));
		}
		return list;
	}

	/**
	 * Gets the objects standing on a tile (the south-west tile of the
	 * bigger ones).
	 * @param position The tile.
	 * @return The objects.
	 */
	public List<StaticObject> getObjects(Position position) {
		List<StaticObject> list = new ArrayList<>(2);
		int tile = position.getHeight() << 6 | (position.getX() & 7) << 3 | position.getY() & 7;
		for (int i = 0; i < objectCount; i++) {
			if ((objects[i] & 0xFF) == tile) {
				list.add(unpack(objects[i]));
			}
		}
		return list;
	}

	/**
	 * Gets an object by its id and the tile it stands on.
	 * @param id The object's id.
	 * @param position The tile.
	 * @return The object, or {@code null} if it is not there.
	 */
	public StaticObject getObject(int id, Position position) {
		int tile = position.getHeight() << 6 | (position.getX() & 7) << 3 | position.getY() & 7;
		for (int i = 0; i < objectCount; i++) {
			if ((objects[i] & 0xFF) == tile && objects[i] >>> 15 == id) {
				return unpack(objects[i]);
			}
		}
		return null;
	}

	/**
	 * Packs an object into an {@code int}: its id (16 bits), type (5),
	 * rotation (2), plane (2) and x and y within the region (3 each).
	 * @param object The object.
	 * @return The packed object.
	 */
	private static int pack(StaticObject object) {
		Position position = object.position();
		return object.id() << 15 | object.type().getValue() << 10 | object.rotation() << 8 | position.getHeight() << 6
				| (position.getX() & 7) << 3 | position.getY() & 7;
	}

	/**
	 * Unpacks an object.
	 * @param packed The packed object.
	 * @return The object.
	 */
	private StaticObject unpack(int packed) {
		int x = coordinates.getAbsoluteX() + (packed >> 3 & 7);
		int y = coordinates.getAbsoluteY() + (packed & 7);
		Position position = new Position(x, y, packed >> 6 & 3);
		return new StaticObject(packed >>> 15, position, ObjectType.valueOf(packed >> 10 & 0x1F), packed >> 8 & 3);
	}

	/**
	 * Gets the items on the ground here, oldest first.
	 * @return The items, a view that cannot be changed.
	 */
	public List<GroundItem> getGroundItems() {
		return groundItems == null ? List.of() : Collections.unmodifiableList(groundItems);
	}

	/**
	 * Gets the items on the ground here, oldest first, for {@link
	 * GroundItems} to read without a view.
	 * @return The items, or null if there are none.
	 */
	List<GroundItem> groundItems() {
		return groundItems;
	}

	/**
	 * Checks if an item has ever lain here.
	 * @return {@code true} if one has.
	 */
	boolean hadGroundItems() {
		return hadGroundItems;
	}

	/**
	 * Adds an item on the ground.
	 * @param item The item, which must lie in this region.
	 */
	void addGroundItem(GroundItem item) {
		if (groundItems == null) {
			groundItems = new ArrayList<>(4);
		}
		groundItems.add(item);
		hadGroundItems = true;
	}

	/**
	 * Removes an item from the ground.
	 * @param item The item.
	 * @return {@code true} if it was here.
	 */
	boolean removeGroundItem(GroundItem item) {
		if (groundItems == null) {
			return false;
		}
		for (int i = 0; i < groundItems.size(); i++) {
			if (groundItems.get(i) == item) {
				groundItems.remove(i);
				if (groundItems.isEmpty()) {
					groundItems = null;
				}
				return true;
			}
		}
		return false;
	}

	@Override
	public String toString() {
		return Region.class.getSimpleName() + " [x=" + coordinates.getX() + ", y=" + coordinates.getY() + ", objects="
				+ objectCount + ", ground items=" + (groundItems == null ? 0 : groundItems.size()) + "]";
	}

}
