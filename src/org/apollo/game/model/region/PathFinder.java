package org.apollo.game.model.region;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.apollo.game.model.Position;

/**
 * Finds paths the way the client does (its {@code tryMove}): a breadth-first
 * search over the collision map in a 104 by 104 window centred on the start,
 * trying west, east, south, north, then the diagonals, and stopping at the
 * destination, or where an object, wall or character there is reached. A
 * path found here is the path the client would walk.
 * <p>
 * The client clears two 104 by 104 arrays for every search. Here each search
 * gets a new generation number and a tile counts as visited only if it was
 * marked in this generation, so a search costs only what it explores: chasing
 * a target a few tiles away touches a few dozen tiles. A path finder is not
 * thread-safe; the world's is for the game thread.
 */
public final class PathFinder {

	/**
	 * The width and length of the window searched, as the client's scene.
	 */
	public static final int SIZE = 104;

	/**
	 * The flags of the window's edge, which the client closes off.
	 */
	private static final int CLOSED = 0xFFFFFF;

	/**
	 * The size of the search's queue, as the client's.
	 */
	private static final int QUEUE_SIZE = 4000;

	/**
	 * The cost of a tile not reached.
	 */
	private static final int UNREACHED = 99999999;

	/**
	 * The collision map.
	 */
	private final CollisionMap collision;

	/**
	 * Each tile's direction back towards the start, as the client's: 1 means
	 * the step came from the north (the way back is up), 2 east, 4 south, 8
	 * west, sums for diagonals, 99 the start.
	 */
	private final int[] directions = new int[SIZE * SIZE];

	/**
	 * Each tile's distance from the start, in steps.
	 */
	private final int[] costs = new int[SIZE * SIZE];

	/**
	 * The generation each tile was last visited in.
	 */
	private final int[] visited = new int[SIZE * SIZE];

	/**
	 * The search's queue of tiles, x and y.
	 */
	private final int[] queueX = new int[QUEUE_SIZE], queueY = new int[QUEUE_SIZE];

	/**
	 * The current generation.
	 */
	private int generation;

	/**
	 * Creates a path finder.
	 * @param collision The collision map.
	 */
	public PathFinder(CollisionMap collision) {
		this.collision = collision;
	}

	/**
	 * Finds a path to a tile.
	 * @param source Where the path starts.
	 * @param destination The tile.
	 * @param nearest Whether, if the tile cannot be reached, to go to the
	 *     nearest reached tile around it instead, as the client does when a
	 *     player clicks the map.
	 * @return The path's waypoints (see {@link #find}), or null if there is
	 * none.
	 */
	public List<Position> findTile(Position source, Position destination, boolean nearest) {
		return find(source, destination.getX(), destination.getY(), -1, 0, 0, 0, 0, nearest);
	}

	/**
	 * Finds a path to stand next to an object or character: on one of its
	 * sides, with no wall between, as the client walks to a player or NPC it
	 * interacts with (a 1 by 1 object).
	 * @param source Where the path starts.
	 * @param x The object's (south-west) x coordinate.
	 * @param y The object's (south-west) y coordinate.
	 * @param width The object's width, after rotation.
	 * @param length The object's length, after rotation.
	 * @param barredSides The sides it cannot be reached from (see
	 *     {@link CollisionMap#reachedObject}).
	 * @return The path's waypoints, or null if there is none.
	 */
	public List<Position> findObject(Position source, int x, int y, int width, int length, int barredSides) {
		return find(source, x, y, -1, 0, width, length, barredSides, false);
	}

	/**
	 * Finds a path, as the client does.
	 * @param source Where the path starts.
	 * @param destinationX The destination's x coordinate.
	 * @param destinationY The destination's y coordinate.
	 * @param wallType The type of the wall or wall decoration at the
	 *     destination to reach (see {@link CollisionMap#reachedWall} and
	 *     {@link CollisionMap#reachedWallDecoration}), or -1.
	 * @param wallRotation The wall's rotation.
	 * @param width The width of the object at the destination to reach (see
	 *     {@link CollisionMap#reachedObject}), or 0.
	 * @param length The object's length, or 0.
	 * @param barredSides The sides the object cannot be reached from.
	 * @param nearest Whether, if nothing is reached, to go to the reached tile
	 *     around the destination with the shortest path.
	 * @return The path's waypoints: the tiles where it changes direction, and
	 * its last tile, in walking order, without the start (empty if the start
	 * is already there); or null if there is no path, or the destination is
	 * outside the window.
	 */
	public List<Position> find(Position source, int destinationX, int destinationY, int wallType, int wallRotation,
			int width, int length, int barredSides, boolean nearest) {
		int plane = source.getHeight();
		int baseX = source.getX() - SIZE / 2;
		int baseY = source.getY() - SIZE / 2;
		int srcX = SIZE / 2;
		int srcY = SIZE / 2;
		int dx = destinationX - baseX;
		int dy = destinationY - baseY;
		if (dx < 0 || dy < 0 || dx >= SIZE || dy >= SIZE) {
			return null;
		}

		if (++generation == Integer.MAX_VALUE) {
			Arrays.fill(visited, 0);
			generation = 1;
		}
		visit(srcX, srcY, 99, 0);

		int head = 0;
		int tail = 0;
		queueX[tail] = srcX;
		queueY[tail] = srcY;
		tail++;

		boolean arrived = false;
		int x = srcX;
		int y = srcY;
		while (head != tail) {
			x = queueX[head];
			y = queueY[head];
			head = (head + 1) % QUEUE_SIZE;

			if (x == dx && y == dy) {
				arrived = true;
				break;
			}
			int worldX = baseX + x;
			int worldY = baseY + y;
			if (wallType != -1) {
				if ((wallType < 4 || wallType == 9)
						&& collision.reachedWall(worldX, worldY, plane, destinationX, destinationY, wallType, wallRotation)) {
					arrived = true;
					break;
				}
				if (wallType < 9 && collision.reachedWallDecoration(worldX, worldY, plane, destinationX, destinationY,
						wallType, wallRotation)) {
					arrived = true;
					break;
				}
			}
			if (width != 0 && length != 0
					&& collision.reachedObject(worldX, worldY, plane, destinationX, destinationY, width, length, barredSides)) {
				arrived = true;
				break;
			}

			int cost = costs[x * SIZE + y] + 1;
			if (x > 0 && unvisited(x - 1, y) && (flags(baseX, baseY, x - 1, y, plane) & CollisionFlag.MASK_WEST) == 0) {
				tail = enqueue(tail, x - 1, y, 2, cost);
			}
			if (x < SIZE - 1 && unvisited(x + 1, y) && (flags(baseX, baseY, x + 1, y, plane) & CollisionFlag.MASK_EAST) == 0) {
				tail = enqueue(tail, x + 1, y, 8, cost);
			}
			if (y > 0 && unvisited(x, y - 1) && (flags(baseX, baseY, x, y - 1, plane) & CollisionFlag.MASK_SOUTH) == 0) {
				tail = enqueue(tail, x, y - 1, 1, cost);
			}
			if (y < SIZE - 1 && unvisited(x, y + 1) && (flags(baseX, baseY, x, y + 1, plane) & CollisionFlag.MASK_NORTH) == 0) {
				tail = enqueue(tail, x, y + 1, 4, cost);
			}
			if (x > 0 && y > 0 && unvisited(x - 1, y - 1)
					&& (flags(baseX, baseY, x - 1, y - 1, plane) & CollisionFlag.MASK_SOUTH_WEST) == 0
					&& (flags(baseX, baseY, x - 1, y, plane) & CollisionFlag.MASK_WEST) == 0
					&& (flags(baseX, baseY, x, y - 1, plane) & CollisionFlag.MASK_SOUTH) == 0) {
				tail = enqueue(tail, x - 1, y - 1, 3, cost);
			}
			if (x < SIZE - 1 && y > 0 && unvisited(x + 1, y - 1)
					&& (flags(baseX, baseY, x + 1, y - 1, plane) & CollisionFlag.MASK_SOUTH_EAST) == 0
					&& (flags(baseX, baseY, x + 1, y, plane) & CollisionFlag.MASK_EAST) == 0
					&& (flags(baseX, baseY, x, y - 1, plane) & CollisionFlag.MASK_SOUTH) == 0) {
				tail = enqueue(tail, x + 1, y - 1, 9, cost);
			}
			if (x > 0 && y < SIZE - 1 && unvisited(x - 1, y + 1)
					&& (flags(baseX, baseY, x - 1, y + 1, plane) & CollisionFlag.MASK_NORTH_WEST) == 0
					&& (flags(baseX, baseY, x - 1, y, plane) & CollisionFlag.MASK_WEST) == 0
					&& (flags(baseX, baseY, x, y + 1, plane) & CollisionFlag.MASK_NORTH) == 0) {
				tail = enqueue(tail, x - 1, y + 1, 6, cost);
			}
			if (x < SIZE - 1 && y < SIZE - 1 && unvisited(x + 1, y + 1)
					&& (flags(baseX, baseY, x + 1, y + 1, plane) & CollisionFlag.MASK_NORTH_EAST) == 0
					&& (flags(baseX, baseY, x + 1, y, plane) & CollisionFlag.MASK_EAST) == 0
					&& (flags(baseX, baseY, x, y + 1, plane) & CollisionFlag.MASK_NORTH) == 0) {
				tail = enqueue(tail, x + 1, y + 1, 12, cost);
			}
		}

		if (!arrived) {
			if (!nearest) {
				return null;
			}
			int min = 100;
			for (int px = dx - 1; px <= dx + 1; px++) {
				for (int py = dy - 1; py <= dy + 1; py++) {
					if (px >= 0 && py >= 0 && px < SIZE && py < SIZE && cost(px, py) < min) {
						min = cost(px, py);
						x = px;
						y = py;
						arrived = true;
					}
				}
			}
			if (!arrived) {
				return null;
			}
		}

		// walk back to the start, noting where the direction changes
		List<Position> waypoints = new ArrayList<>();
		if (x == srcX && y == srcY) {
			return waypoints;
		}
		waypoints.add(new Position(baseX + x, baseY + y, plane));
		int direction = directions[x * SIZE + y];
		int next = direction;
		while (x != srcX || y != srcY) {
			if (next != direction) {
				direction = next;
				waypoints.add(new Position(baseX + x, baseY + y, plane));
			}
			if ((next & 2) != 0) {
				x++;
			} else if ((next & 8) != 0) {
				x--;
			}
			if ((next & 1) != 0) {
				y++;
			} else if ((next & 4) != 0) {
				y--;
			}
			next = directions[x * SIZE + y];
		}
		Collections.reverse(waypoints);
		return waypoints;
	}

	/**
	 * Gets a window tile's flags: the edge is closed, as in the client.
	 * @param baseX The window's first x coordinate.
	 * @param baseY The window's first y coordinate.
	 * @param x The x coordinate in the window.
	 * @param y The y coordinate in the window.
	 * @param plane The plane.
	 * @return The flags.
	 */
	private int flags(int baseX, int baseY, int x, int y, int plane) {
		if (x == 0 || y == 0 || x == SIZE - 1 || y == SIZE - 1) {
			return CLOSED;
		}
		return collision.getFlags(baseX + x, baseY + y, plane);
	}

	/**
	 * Gets whether a window tile is unvisited in this search.
	 * @param x The x coordinate in the window.
	 * @param y The y coordinate in the window.
	 * @return {@code true} if it is.
	 */
	private boolean unvisited(int x, int y) {
		return visited[x * SIZE + y] != generation;
	}

	/**
	 * Gets a window tile's distance from the start in this search.
	 * @param x The x coordinate in the window.
	 * @param y The y coordinate in the window.
	 * @return The distance, or {@link #UNREACHED}.
	 */
	private int cost(int x, int y) {
		return unvisited(x, y) ? UNREACHED : costs[x * SIZE + y];
	}

	/**
	 * Marks a window tile visited.
	 * @param x The x coordinate in the window.
	 * @param y The y coordinate in the window.
	 * @param direction The direction back towards the start.
	 * @param cost The distance from the start.
	 */
	private void visit(int x, int y, int direction, int cost) {
		int index = x * SIZE + y;
		visited[index] = generation;
		directions[index] = direction;
		costs[index] = cost;
	}

	/**
	 * Visits a window tile and adds it to the queue.
	 * @param tail The queue's tail.
	 * @param x The x coordinate in the window.
	 * @param y The y coordinate in the window.
	 * @param direction The direction back towards the start.
	 * @param cost The distance from the start.
	 * @return The new tail.
	 */
	private int enqueue(int tail, int x, int y, int direction, int cost) {
		queueX[tail] = x;
		queueY[tail] = y;
		visit(x, y, direction, cost);
		return (tail + 1) % QUEUE_SIZE;
	}

}
