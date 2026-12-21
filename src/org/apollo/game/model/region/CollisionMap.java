package org.apollo.game.model.region;

import static org.apollo.game.model.region.CollisionFlag.*;

import org.apollo.game.model.Direction;
import org.apollo.game.model.Position;

/**
 * The collision flags of the whole map, and the rules that use them, which
 * are the client's: walls, solid objects and blocked floors are flagged as the
 * client's scene builder flags them, and a step is allowed exactly when the
 * client's pathfinder would take it. A server and client that agree on every
 * flag agree on every path.
 * <p>
 * Coordinates are tile coordinates; planes are the planes players are on
 * (objects and blocked tiles under a bridge belong to the plane below, as in
 * the client; see {@link MapLoader}). A tile with no map data is blocked
 * ({@link CollisionFlag#NO_MAP}), as in the client; but until a map is loaded
 * at all, every tile is open, so the server runs without a cache (as tests
 * do).
 */
public final class CollisionMap {

	/**
	 * Half a tile in the 16.16 fixed point the line of sight is traced in.
	 */
	private static final int HALF_TILE = 1 << 15;

	/**
	 * The regions holding the flags.
	 */
	private final RegionRepository regions;

	/**
	 * Creates the collision map.
	 * @param regions The regions holding the flags.
	 */
	public CollisionMap(RegionRepository regions) {
		this.regions = regions;
	}

	/**
	 * Gets a tile's flags.
	 * @param x The tile's x coordinate.
	 * @param y The tile's y coordinate.
	 * @param plane The plane.
	 * @return The flags, {@link CollisionFlag#NO_MAP} where there is no map,
	 * or 0 everywhere if no map is loaded.
	 */
	public int getFlags(int x, int y, int plane) {
		Region region = regions.get(x, y);
		if (region == null) {
			return regions.isLoaded() ? NO_MAP : 0;
		}
		return region.getFlags(x & 7, y & 7, plane);
	}

	/**
	 * Adds flags to a tile. Tiles with no map keep only {@link
	 * CollisionFlag#NO_MAP}.
	 * @param x The tile's x coordinate.
	 * @param y The tile's y coordinate.
	 * @param plane The plane.
	 * @param flags The flags.
	 */
	public void add(int x, int y, int plane, int flags) {
		Region region = regions.get(x, y);
		if (region != null) {
			region.addFlags(x & 7, y & 7, plane, flags);
		}
	}

	/**
	 * Removes flags from a tile.
	 * @param x The tile's x coordinate.
	 * @param y The tile's y coordinate.
	 * @param plane The plane.
	 * @param flags The flags.
	 */
	public void remove(int x, int y, int plane, int flags) {
		Region region = regions.get(x, y);
		if (region != null) {
			region.removeFlags(x & 7, y & 7, plane, flags);
		}
	}

	/**
	 * Flags a wall (object types 0 to 3), on both tiles it separates.
	 * @param x The wall's x coordinate.
	 * @param y The wall's y coordinate.
	 * @param plane The plane.
	 * @param type The wall's type: 0 straight, 1 or 3 a corner post, 2 two
	 *     walls meeting at a corner.
	 * @param rotation The wall's rotation.
	 * @param impenetrable Whether it blocks projectiles too.
	 */
	public void addWall(int x, int y, int plane, int type, int rotation, boolean impenetrable) {
		wall(x, y, plane, type, rotation, impenetrable, true);
	}

	/**
	 * Removes a wall's flags (see {@link #addWall}).
	 * @param x The wall's x coordinate.
	 * @param y The wall's y coordinate.
	 * @param plane The plane.
	 * @param type The wall's type.
	 * @param rotation The wall's rotation.
	 * @param impenetrable Whether it blocks projectiles too.
	 */
	public void removeWall(int x, int y, int plane, int type, int rotation, boolean impenetrable) {
		wall(x, y, plane, type, rotation, impenetrable, false);
	}

	/**
	 * Flags every tile an object covers.
	 * @param x The object's (south-west) x coordinate.
	 * @param y The object's (south-west) y coordinate.
	 * @param plane The plane.
	 * @param width The object's width, before rotation.
	 * @param length The object's length, before rotation.
	 * @param rotation The object's rotation: 1 and 3 swap width and length.
	 * @param impenetrable Whether it blocks projectiles too.
	 */
	public void addObject(int x, int y, int plane, int width, int length, int rotation, boolean impenetrable) {
		object(x, y, plane, width, length, rotation, impenetrable, true);
	}

	/**
	 * Removes an object's flags (see {@link #addObject}).
	 * @param x The object's x coordinate.
	 * @param y The object's y coordinate.
	 * @param plane The plane.
	 * @param width The object's width, before rotation.
	 * @param length The object's length, before rotation.
	 * @param rotation The object's rotation.
	 * @param impenetrable Whether it blocks projectiles too.
	 */
	public void removeObject(int x, int y, int plane, int width, int length, int rotation, boolean impenetrable) {
		object(x, y, plane, width, length, rotation, impenetrable, false);
	}

	/**
	 * Blocks a tile's floor.
	 * @param x The tile's x coordinate.
	 * @param y The tile's y coordinate.
	 * @param plane The plane.
	 */
	public void blockFloor(int x, int y, int plane) {
		add(x, y, plane, FLOOR_BLOCKED);
	}

	/**
	 * Unblocks a tile's floor.
	 * @param x The tile's x coordinate.
	 * @param y The tile's y coordinate.
	 * @param plane The plane.
	 */
	public void unblockFloor(int x, int y, int plane) {
		remove(x, y, plane, FLOOR_BLOCKED);
	}

	/**
	 * Gets whether a character on a tile can take one step in a direction,
	 * exactly as the client's pathfinder decides: the tile stepped into must
	 * not be blocked or walled on the side stepped through, and a diagonal
	 * step must also be possible as both of its straight steps.
	 * @param x The tile's x coordinate.
	 * @param y The tile's y coordinate.
	 * @param plane The plane.
	 * @param direction The direction.
	 * @return {@code true} if the step can be taken.
	 */
	public boolean traversable(int x, int y, int plane, Direction direction) {
		return switch (direction) {
			case NONE -> true;
			case WEST -> (getFlags(x - 1, y, plane) & MASK_WEST) == 0;
			case EAST -> (getFlags(x + 1, y, plane) & MASK_EAST) == 0;
			case SOUTH -> (getFlags(x, y - 1, plane) & MASK_SOUTH) == 0;
			case NORTH -> (getFlags(x, y + 1, plane) & MASK_NORTH) == 0;
			case SOUTH_WEST -> (getFlags(x - 1, y - 1, plane) & MASK_SOUTH_WEST) == 0
					&& (getFlags(x - 1, y, plane) & MASK_WEST) == 0 && (getFlags(x, y - 1, plane) & MASK_SOUTH) == 0;
			case SOUTH_EAST -> (getFlags(x + 1, y - 1, plane) & MASK_SOUTH_EAST) == 0
					&& (getFlags(x + 1, y, plane) & MASK_EAST) == 0 && (getFlags(x, y - 1, plane) & MASK_SOUTH) == 0;
			case NORTH_WEST -> (getFlags(x - 1, y + 1, plane) & MASK_NORTH_WEST) == 0
					&& (getFlags(x - 1, y, plane) & MASK_WEST) == 0 && (getFlags(x, y + 1, plane) & MASK_NORTH) == 0;
			case NORTH_EAST -> (getFlags(x + 1, y + 1, plane) & MASK_NORTH_EAST) == 0
					&& (getFlags(x + 1, y, plane) & MASK_EAST) == 0 && (getFlags(x, y + 1, plane) & MASK_NORTH) == 0;
		};
	}

	/**
	 * Gets whether a character can take one step in a direction from a
	 * position.
	 * @param position The position.
	 * @param direction The direction.
	 * @return {@code true} if the step can be taken.
	 */
	public boolean traversable(Position position, Direction direction) {
		return traversable(position.getX(), position.getY(), position.getHeight(), direction);
	}

	/**
	 * Gets whether a character on a tile has reached an object (or another
	 * character, as a 1 by 1 object): it is on the object, or next to one of
	 * its sides (not a corner) with no wall between and that side not barred
	 * by the object's interaction sides. The client's {@code reachedLoc}.
	 * @param x The character's x coordinate.
	 * @param y The character's y coordinate.
	 * @param plane The plane.
	 * @param objectX The object's (south-west) x coordinate.
	 * @param objectY The object's (south-west) y coordinate.
	 * @param width The object's width, after rotation.
	 * @param length The object's length, after rotation.
	 * @param barredSides The sides it cannot be reached from (1 north, 2
	 *     east, 4 south, 8 west), after rotation, or 0.
	 * @return {@code true} if it has reached it.
	 */
	public boolean reachedObject(int x, int y, int plane, int objectX, int objectY, int width, int length,
			int barredSides) {
		int maxX = objectX + width - 1;
		int maxY = objectY + length - 1;
		int flags = getFlags(x, y, plane);
		if (x >= objectX && x <= maxX && y >= objectY && y <= maxY) {
			return true;
		} else if (x == objectX - 1 && y >= objectY && y <= maxY && (flags & WALL_EAST) == 0 && (barredSides & 8) == 0) {
			return true;
		} else if (x == maxX + 1 && y >= objectY && y <= maxY && (flags & WALL_WEST) == 0 && (barredSides & 2) == 0) {
			return true;
		} else if (y == objectY - 1 && x >= objectX && x <= maxX && (flags & WALL_NORTH) == 0 && (barredSides & 4) == 0) {
			return true;
		}
		return y == maxY + 1 && x >= objectX && x <= maxX && (flags & WALL_SOUTH) == 0 && (barredSides & 1) == 0;
	}

	/**
	 * Gets whether a character on a tile has reached a wall (object types 0, 2
	 * and 9): it stands where the wall can be used from. The client's
	 * {@code reachedDestination}; walls of other types are never reached.
	 * @param x The character's x coordinate.
	 * @param y The character's y coordinate.
	 * @param plane The plane.
	 * @param wallX The wall's x coordinate.
	 * @param wallY The wall's y coordinate.
	 * @param type The wall's type.
	 * @param rotation The wall's rotation.
	 * @return {@code true} if it has reached it.
	 */
	public boolean reachedWall(int x, int y, int plane, int wallX, int wallY, int type, int rotation) {
		if (x == wallX && y == wallY) {
			return true;
		}
		int flags = getFlags(x, y, plane);
		int dx = wallX;
		int dy = wallY;
		if (type == 0) {
			if (rotation == 0) {
				return x == dx - 1 && y == dy || x == dx && y == dy + 1 && (flags & MASK_NORTH) == 0
						|| x == dx && y == dy - 1 && (flags & MASK_SOUTH) == 0;
			} else if (rotation == 1) {
				return x == dx && y == dy + 1 || x == dx - 1 && y == dy && (flags & MASK_WEST) == 0
						|| x == dx + 1 && y == dy && (flags & MASK_EAST) == 0;
			} else if (rotation == 2) {
				return x == dx + 1 && y == dy || x == dx && y == dy + 1 && (flags & MASK_NORTH) == 0
						|| x == dx && y == dy - 1 && (flags & MASK_SOUTH) == 0;
			} else if (rotation == 3) {
				return x == dx && y == dy - 1 || x == dx - 1 && y == dy && (flags & MASK_WEST) == 0
						|| x == dx + 1 && y == dy && (flags & MASK_EAST) == 0;
			}
		} else if (type == 2) {
			if (rotation == 0) {
				return x == dx - 1 && y == dy || x == dx && y == dy + 1
						|| x == dx + 1 && y == dy && (flags & MASK_EAST) == 0
						|| x == dx && y == dy - 1 && (flags & MASK_SOUTH) == 0;
			} else if (rotation == 1) {
				return x == dx - 1 && y == dy && (flags & MASK_WEST) == 0 || x == dx && y == dy + 1
						|| x == dx + 1 && y == dy || x == dx && y == dy - 1 && (flags & MASK_SOUTH) == 0;
			} else if (rotation == 2) {
				return x == dx - 1 && y == dy && (flags & MASK_WEST) == 0
						|| x == dx && y == dy + 1 && (flags & MASK_NORTH) == 0 || x == dx + 1 && y == dy
						|| x == dx && y == dy - 1;
			} else if (rotation == 3) {
				return x == dx - 1 && y == dy || x == dx && y == dy + 1 && (flags & MASK_NORTH) == 0
						|| x == dx + 1 && y == dy && (flags & MASK_EAST) == 0 || x == dx && y == dy - 1;
			}
		} else if (type == 9) {
			return x == dx && y == dy + 1 && (flags & WALL_SOUTH) == 0
					|| x == dx && y == dy - 1 && (flags & WALL_NORTH) == 0
					|| x == dx - 1 && y == dy && (flags & WALL_EAST) == 0
					|| x == dx + 1 && y == dy && (flags & WALL_WEST) == 0;
		}
		return false;
	}

	/**
	 * Gets whether a character on a tile has reached wall decoration (object
	 * types 6, 7 and 8): it stands on the side the decoration is on. The
	 * client's {@code reachedWall}; decoration of other types is never
	 * reached.
	 * @param x The character's x coordinate.
	 * @param y The character's y coordinate.
	 * @param plane The plane.
	 * @param decorationX The decoration's x coordinate.
	 * @param decorationY The decoration's y coordinate.
	 * @param type The decoration's type.
	 * @param rotation The decoration's rotation.
	 * @return {@code true} if it has reached it.
	 */
	public boolean reachedWallDecoration(int x, int y, int plane, int decorationX, int decorationY, int type,
			int rotation) {
		if (x == decorationX && y == decorationY) {
			return true;
		}
		int flags = getFlags(x, y, plane);
		int dx = decorationX;
		int dy = decorationY;
		if (type == 6 || type == 7) {
			if (type == 7) {
				rotation = (rotation + 2) & 3;
			}
			if (rotation == 0) {
				return x == dx + 1 && y == dy && (flags & WALL_WEST) == 0 || x == dx && y == dy - 1 && (flags & WALL_NORTH) == 0;
			} else if (rotation == 1) {
				return x == dx - 1 && y == dy && (flags & WALL_EAST) == 0 || x == dx && y == dy - 1 && (flags & WALL_NORTH) == 0;
			} else if (rotation == 2) {
				return x == dx - 1 && y == dy && (flags & WALL_EAST) == 0 || x == dx && y == dy + 1 && (flags & WALL_SOUTH) == 0;
			} else if (rotation == 3) {
				return x == dx + 1 && y == dy && (flags & WALL_WEST) == 0 || x == dx && y == dy + 1 && (flags & WALL_SOUTH) == 0;
			}
		} else if (type == 8) {
			return x == dx && y == dy + 1 && (flags & WALL_SOUTH) == 0
					|| x == dx && y == dy - 1 && (flags & WALL_NORTH) == 0
					|| x == dx - 1 && y == dy && (flags & WALL_EAST) == 0
					|| x == dx + 1 && y == dy && (flags & WALL_WEST) == 0;
		}
		return false;
	}

	/**
	 * Gets whether there is a line of sight from one tile to another: whether
	 * a projectile (an arrow, a spell) can fly between them. Only the
	 * projectile flags count, so a fence or a low wall that blocks walking but
	 * not projectiles can be shot over.
	 * <p>
	 * The line is RuneScape's: from the centre of the first tile, it steps a
	 * tile at a time along the longer axis, moving along the shorter one in
	 * 16.16 fixed point, and is blocked by a tile that blocks projectiles or by
	 * a projectile-blocking wall on the side it enters a tile from. The last
	 * tile's own blocking does not count (it holds the target). The line from
	 * A to B is not always the line from B to A.
	 * @param x The first tile's x coordinate.
	 * @param y The first tile's y coordinate.
	 * @param plane The plane.
	 * @param targetX The last tile's x coordinate.
	 * @param targetY The last tile's y coordinate.
	 * @return {@code true} if nothing blocks it.
	 */
	public boolean hasLineOfSight(int x, int y, int plane, int targetX, int targetY) {
		int deltaX = targetX - x;
		int deltaY = targetY - y;
		int lengthX = Math.abs(deltaX);
		int lengthY = Math.abs(deltaY);
		boolean east = deltaX >= 0;
		boolean north = deltaY >= 0;
		// a step east enters a tile through its west side, and so on
		int enterX = (east ? PROJECTILE_WEST : PROJECTILE_EAST) | PROJECTILE_OCCUPIED;
		int enterY = (north ? PROJECTILE_SOUTH : PROJECTILE_NORTH) | PROJECTILE_OCCUPIED;

		if (lengthX > lengthY) {
			int stepX = east ? 1 : -1;
			int scaledY = (y << 16) + HALF_TILE + (north ? 0 : -1);
			int slope = (deltaY << 16) / lengthX;
			for (int currentX = x; currentX != targetX; ) {
				currentX += stepX;
				int currentY = scaledY >> 16;
				if ((getFlags(currentX, currentY, plane) & sightMask(enterX, currentX, currentY, targetX, targetY)) != 0) {
					return false;
				}
				scaledY += slope;
				int nextY = scaledY >> 16;
				if (nextY != currentY
						&& (getFlags(currentX, nextY, plane) & sightMask(enterY, currentX, nextY, targetX, targetY)) != 0) {
					return false;
				}
			}
		} else if (lengthY > 0) {
			int stepY = north ? 1 : -1;
			int scaledX = (x << 16) + HALF_TILE + (east ? 0 : -1);
			int slope = (deltaX << 16) / lengthY;
			for (int currentY = y; currentY != targetY; ) {
				currentY += stepY;
				int currentX = scaledX >> 16;
				if ((getFlags(currentX, currentY, plane) & sightMask(enterY, currentX, currentY, targetX, targetY)) != 0) {
					return false;
				}
				scaledX += slope;
				int nextX = scaledX >> 16;
				if (nextX != currentX
						&& (getFlags(nextX, currentY, plane) & sightMask(enterX, nextX, currentY, targetX, targetY)) != 0) {
					return false;
				}
			}
		}
		return true;
	}

	/**
	 * Gets the flags that block a line of sight entering a tile: on the last
	 * tile, only its walls.
	 * @param mask The flags that block it elsewhere.
	 * @param x The tile's x coordinate.
	 * @param y The tile's y coordinate.
	 * @param targetX The last tile's x coordinate.
	 * @param targetY The last tile's y coordinate.
	 * @return The flags.
	 */
	private static int sightMask(int mask, int x, int y, int targetX, int targetY) {
		return x == targetX && y == targetY ? mask & ~PROJECTILE_OCCUPIED : mask;
	}

	/**
	 * Adds or removes a wall's flags.
	 * @param x The wall's x coordinate.
	 * @param y The wall's y coordinate.
	 * @param plane The plane.
	 * @param type The wall's type.
	 * @param rotation The wall's rotation.
	 * @param impenetrable Whether it blocks projectiles too.
	 * @param add {@code true} to add the flags, {@code false} to remove them.
	 */
	private void wall(int x, int y, int plane, int type, int rotation, boolean impenetrable, boolean add) {
		wallFlags(x, y, plane, type, rotation, false, add);
		if (impenetrable) {
			wallFlags(x, y, plane, type, rotation, true, add);
		}
	}

	/**
	 * Adds or removes one set of a wall's flags: for walking, or for
	 * projectiles (the same flags, shifted up 9 bits).
	 * @param x The wall's x coordinate.
	 * @param y The wall's y coordinate.
	 * @param plane The plane.
	 * @param type The wall's type.
	 * @param rotation The wall's rotation.
	 * @param projectile {@code true} for the projectile flags.
	 * @param add {@code true} to add the flags, {@code false} to remove them.
	 */
	private void wallFlags(int x, int y, int plane, int type, int rotation, boolean projectile, boolean add) {
		int shift = projectile ? 9 : 0;
		if (type == 0) {
			switch (rotation) {
				case 0 -> { flag(x, y, plane, WALL_WEST << shift, add); flag(x - 1, y, plane, WALL_EAST << shift, add); }
				case 1 -> { flag(x, y, plane, WALL_NORTH << shift, add); flag(x, y + 1, plane, WALL_SOUTH << shift, add); }
				case 2 -> { flag(x, y, plane, WALL_EAST << shift, add); flag(x + 1, y, plane, WALL_WEST << shift, add); }
				case 3 -> { flag(x, y, plane, WALL_SOUTH << shift, add); flag(x, y - 1, plane, WALL_NORTH << shift, add); }
				default -> throw new IllegalArgumentException("rotation " + rotation);
			}
		} else if (type == 1 || type == 3) {
			switch (rotation) {
				case 0 -> { flag(x, y, plane, WALL_NORTH_WEST << shift, add); flag(x - 1, y + 1, plane, WALL_SOUTH_EAST << shift, add); }
				case 1 -> { flag(x, y, plane, WALL_NORTH_EAST << shift, add); flag(x + 1, y + 1, plane, WALL_SOUTH_WEST << shift, add); }
				case 2 -> { flag(x, y, plane, WALL_SOUTH_EAST << shift, add); flag(x + 1, y - 1, plane, WALL_NORTH_WEST << shift, add); }
				case 3 -> { flag(x, y, plane, WALL_SOUTH_WEST << shift, add); flag(x - 1, y - 1, plane, WALL_NORTH_EAST << shift, add); }
				default -> throw new IllegalArgumentException("rotation " + rotation);
			}
		} else if (type == 2) {
			switch (rotation) {
				case 0 -> {
					flag(x, y, plane, (WALL_WEST | WALL_NORTH) << shift, add);
					flag(x - 1, y, plane, WALL_EAST << shift, add);
					flag(x, y + 1, plane, WALL_SOUTH << shift, add);
				}
				case 1 -> {
					flag(x, y, plane, (WALL_EAST | WALL_NORTH) << shift, add);
					flag(x, y + 1, plane, WALL_SOUTH << shift, add);
					flag(x + 1, y, plane, WALL_WEST << shift, add);
				}
				case 2 -> {
					flag(x, y, plane, (WALL_EAST | WALL_SOUTH) << shift, add);
					flag(x + 1, y, plane, WALL_WEST << shift, add);
					flag(x, y - 1, plane, WALL_NORTH << shift, add);
				}
				case 3 -> {
					flag(x, y, plane, (WALL_WEST | WALL_SOUTH) << shift, add);
					flag(x, y - 1, plane, WALL_NORTH << shift, add);
					flag(x - 1, y, plane, WALL_EAST << shift, add);
				}
				default -> throw new IllegalArgumentException("rotation " + rotation);
			}
		}
	}

	/**
	 * Adds or removes the flags of every tile an object covers.
	 * @param x The object's x coordinate.
	 * @param y The object's y coordinate.
	 * @param plane The plane.
	 * @param width The object's width, before rotation.
	 * @param length The object's length, before rotation.
	 * @param rotation The object's rotation.
	 * @param impenetrable Whether it blocks projectiles too.
	 * @param add {@code true} to add the flags, {@code false} to remove them.
	 */
	private void object(int x, int y, int plane, int width, int length, int rotation, boolean impenetrable,
			boolean add) {
		int flags = impenetrable ? OCCUPIED | PROJECTILE_OCCUPIED : OCCUPIED;
		if (rotation == 1 || rotation == 3) {
			int swap = width;
			width = length;
			length = swap;
		}
		for (int dx = 0; dx < width; dx++) {
			for (int dy = 0; dy < length; dy++) {
				flag(x + dx, y + dy, plane, flags, add);
			}
		}
	}

	/**
	 * Adds or removes flags.
	 * @param x The tile's x coordinate.
	 * @param y The tile's y coordinate.
	 * @param plane The plane.
	 * @param flags The flags.
	 * @param add {@code true} to add them, {@code false} to remove them.
	 */
	private void flag(int x, int y, int plane, int flags, boolean add) {
		if (add) {
			add(x, y, plane, flags);
		} else {
			remove(x, y, plane, flags);
		}
	}

}
