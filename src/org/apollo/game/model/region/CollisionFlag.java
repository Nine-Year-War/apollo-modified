package org.apollo.game.model.region;

/**
 * The collision flags of a tile, as the client keeps them: which of its
 * edges and corners have a wall, whether an object covers it, and the same
 * again for projectiles. A wall flag is set on both tiles it separates (a
 * wall on a tile's west edge also sets the east flag of the tile to its
 * west).
 * <p>
 * The masks are the client pathfinder's: a step into a tile is possible when
 * the tile's flags have none of the mask's bits (see
 * {@link CollisionMap#traversable}).
 */
public final class CollisionFlag {

	/**
	 * A wall at the tile's north-west corner.
	 */
	public static final int WALL_NORTH_WEST = 0x1;

	/**
	 * A wall along the tile's north edge.
	 */
	public static final int WALL_NORTH = 0x2;

	/**
	 * A wall at the tile's north-east corner.
	 */
	public static final int WALL_NORTH_EAST = 0x4;

	/**
	 * A wall along the tile's east edge.
	 */
	public static final int WALL_EAST = 0x8;

	/**
	 * A wall at the tile's south-east corner.
	 */
	public static final int WALL_SOUTH_EAST = 0x10;

	/**
	 * A wall along the tile's south edge.
	 */
	public static final int WALL_SOUTH = 0x20;

	/**
	 * A wall at the tile's south-west corner.
	 */
	public static final int WALL_SOUTH_WEST = 0x40;

	/**
	 * A wall along the tile's west edge.
	 */
	public static final int WALL_WEST = 0x80;

	/**
	 * A solid object covers the tile.
	 */
	public static final int OCCUPIED = 0x100;

	/**
	 * A projectile-blocking wall at the tile's north-west corner.
	 */
	public static final int PROJECTILE_NORTH_WEST = 0x200;

	/**
	 * A projectile-blocking wall along the tile's north edge.
	 */
	public static final int PROJECTILE_NORTH = 0x400;

	/**
	 * A projectile-blocking wall at the tile's north-east corner.
	 */
	public static final int PROJECTILE_NORTH_EAST = 0x800;

	/**
	 * A projectile-blocking wall along the tile's east edge.
	 */
	public static final int PROJECTILE_EAST = 0x1000;

	/**
	 * A projectile-blocking wall at the tile's south-east corner.
	 */
	public static final int PROJECTILE_SOUTH_EAST = 0x2000;

	/**
	 * A projectile-blocking wall along the tile's south edge.
	 */
	public static final int PROJECTILE_SOUTH = 0x4000;

	/**
	 * A projectile-blocking wall at the tile's south-west corner.
	 */
	public static final int PROJECTILE_SOUTH_WEST = 0x8000;

	/**
	 * A projectile-blocking wall along the tile's west edge.
	 */
	public static final int PROJECTILE_WEST = 0x10000;

	/**
	 * A projectile-blocking object covers the tile.
	 */
	public static final int PROJECTILE_OCCUPIED = 0x20000;

	/**
	 * A flag the client's masks test but nothing sets.
	 */
	public static final int UNUSED = 0x80000;

	/**
	 * The tile's floor cannot be walked on (its terrain is blocked, or an
	 * interactive ground decoration lies on it).
	 */
	public static final int FLOOR_BLOCKED = 0x200000;

	/**
	 * The tile has no map data, so cannot be walked on: the flags of every
	 * tile outside the map squares in the cache.
	 */
	public static final int NO_MAP = 0x1000000;

	/**
	 * Every flag that stops a tile being entered, whatever the direction.
	 */
	public static final int BLOCKED = NO_MAP | FLOOR_BLOCKED | UNUSED | OCCUPIED;

	/**
	 * The mask of a tile entered moving west.
	 */
	public static final int MASK_WEST = BLOCKED | WALL_EAST; // 0x1280108

	/**
	 * The mask of a tile entered moving east.
	 */
	public static final int MASK_EAST = BLOCKED | WALL_WEST; // 0x1280180

	/**
	 * The mask of a tile entered moving south.
	 */
	public static final int MASK_SOUTH = BLOCKED | WALL_NORTH; // 0x1280102

	/**
	 * The mask of a tile entered moving north.
	 */
	public static final int MASK_NORTH = BLOCKED | WALL_SOUTH; // 0x1280120

	/**
	 * The mask of a tile entered moving south-west.
	 */
	public static final int MASK_SOUTH_WEST = BLOCKED | WALL_NORTH | WALL_NORTH_EAST | WALL_EAST; // 0x128010e

	/**
	 * The mask of a tile entered moving south-east.
	 */
	public static final int MASK_SOUTH_EAST = BLOCKED | WALL_NORTH_WEST | WALL_NORTH | WALL_WEST; // 0x1280183

	/**
	 * The mask of a tile entered moving north-west.
	 */
	public static final int MASK_NORTH_WEST = BLOCKED | WALL_EAST | WALL_SOUTH_EAST | WALL_SOUTH; // 0x1280138

	/**
	 * The mask of a tile entered moving north-east.
	 */
	public static final int MASK_NORTH_EAST = BLOCKED | WALL_SOUTH | WALL_SOUTH_WEST | WALL_WEST; // 0x12801e0

	/**
	 * Default private constructor to prevent instantiation.
	 */
	private CollisionFlag() {

	}

}
