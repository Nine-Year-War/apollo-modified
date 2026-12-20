package org.apollo.game.model.obj;

/**
 * The type of a placed object, which decides how it is drawn and how it
 * blocks: walls (0 to 3) block the edges of their tile, diagonal walls (9),
 * interactable objects (10, 11) and roofs (12 to 21) block every tile under
 * them, ground decoration (22) blocks its tile only if it is interactive, and
 * wall decoration (4 to 8) never blocks.
 */
public enum ObjectType {

	/**
	 * A straight wall along one edge of the tile.
	 */
	STRAIGHT_WALL,

	/**
	 * A post at one corner of the tile.
	 */
	DIAGONAL_CORNER_WALL,

	/**
	 * Two walls meeting at a corner of the tile.
	 */
	ENTIRE_WALL,

	/**
	 * A post at one corner of the tile, outside the walls.
	 */
	RECTANGULAR_CORNER_WALL,

	/**
	 * Decoration on the inside of a straight wall.
	 */
	STRAIGHT_INSIDE_WALL_DECORATION,

	/**
	 * Decoration on the outside of a straight wall.
	 */
	STRAIGHT_OUTSIDE_WALL_DECORATION,

	/**
	 * Decoration on the outside of a diagonal wall.
	 */
	DIAGONAL_OUTSIDE_WALL_DECORATION,

	/**
	 * Decoration on the inside of a diagonal wall.
	 */
	DIAGONAL_INSIDE_WALL_DECORATION,

	/**
	 * Decoration on both sides of a diagonal wall.
	 */
	DIAGONAL_INTERIOR_WALL_DECORATION,

	/**
	 * A wall across the tile's diagonal.
	 */
	DIAGONAL_WALL,

	/**
	 * An object standing on the tile (and the tiles its size covers).
	 */
	INTERACTABLE,

	/**
	 * An object standing on the tile, turned 45 degrees.
	 */
	DIAGONAL_INTERACTABLE,

	/**
	 * A sloped roof.
	 */
	STRAIGHT_SLOPED_ROOF,

	/**
	 * A diagonal sloped roof.
	 */
	DIAGONAL_SLOPED_ROOF,

	/**
	 * A diagonal roof joining two sloped roofs.
	 */
	DIAGONAL_SLOPED_CONNECTING_ROOF,

	/**
	 * A sloped roof's corner, joining two others.
	 */
	STRAIGHT_SLOPED_CORNER_CONNECTING_ROOF,

	/**
	 * A sloped roof's corner.
	 */
	STRAIGHT_SLOPED_CORNER_ROOF,

	/**
	 * A flat roof.
	 */
	STRAIGHT_FLAT_TOP_ROOF,

	/**
	 * A roof's bottom edge.
	 */
	STRAIGHT_BOTTOM_EDGE_ROOF,

	/**
	 * A diagonal roof's bottom edge, joining two others.
	 */
	DIAGONAL_BOTTOM_EDGE_CONNECTING_ROOF,

	/**
	 * A roof's bottom edge, joining two others.
	 */
	STRAIGHT_BOTTOM_EDGE_CONNECTING_ROOF,

	/**
	 * A roof's bottom corner, joining two others.
	 */
	STRAIGHT_BOTTOM_EDGE_CONNECTING_CORNER_ROOF,

	/**
	 * Decoration lying on the ground.
	 */
	GROUND_DECORATION;

	/**
	 * The types, by their value.
	 */
	private static final ObjectType[] VALUES = values();

	/**
	 * Gets a type by its value in the cache.
	 * @param value The value, 0 to 22.
	 * @return The type.
	 * @throws IllegalArgumentException If there is no type with that value.
	 */
	public static ObjectType valueOf(int value) {
		if (value < 0 || value >= VALUES.length) {
			throw new IllegalArgumentException("No object type " + value + ".");
		}
		return VALUES[value];
	}

	/**
	 * Gets the type's value in the cache.
	 * @return The value.
	 */
	public int getValue() {
		return ordinal();
	}

	/**
	 * Gets whether it is a wall along a tile's edges (types 0 to 3).
	 * @return {@code true} if it is.
	 */
	public boolean isWall() {
		return ordinal() <= RECTANGULAR_CORNER_WALL.ordinal();
	}

	/**
	 * Gets whether it is wall decoration (types 4 to 8), which never blocks.
	 * @return {@code true} if it is.
	 */
	public boolean isWallDecoration() {
		return ordinal() >= STRAIGHT_INSIDE_WALL_DECORATION.ordinal()
				&& ordinal() <= DIAGONAL_INTERIOR_WALL_DECORATION.ordinal();
	}

	/**
	 * Gets whether it covers whole tiles: a diagonal wall, an interactable
	 * object or a roof (types 9 to 21).
	 * @return {@code true} if it does.
	 */
	public boolean coversTiles() {
		return ordinal() >= DIAGONAL_WALL.ordinal() && ordinal() <= STRAIGHT_BOTTOM_EDGE_CONNECTING_CORNER_ROOF.ordinal();
	}

}
