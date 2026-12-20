package org.apollo.game.model.region;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import org.apollo.game.model.Position;
import org.junit.jupiter.api.Test;

/**
 * Checks the path finder against the client's own search, transliterated
 * below from the 317 client's {@code Game.tryMove} (scene-local arrays,
 * cleared every search, the same loop), on random maps of walls, posts and
 * objects: both must find the same path, waypoint for waypoint, or both none.
 */
public class TestPathFinderParity {

	/**
	 * The client's scene size.
	 */
	private static final int SIZE = 104;

	/**
	 * The client's search, as it is in the client, returning its waypoints
	 * (destination first, as the client builds them), or null.
	 * @param flags The scene's collision flags, edges closed.
	 * @param srcX The start's scene x.
	 * @param srcZ The start's scene z.
	 * @param dx The destination's scene x.
	 * @param dz The destination's scene z.
	 * @param locWidth The width of an object to reach, or 0.
	 * @param locLength Its length, or 0.
	 * @param tryNearest Whether to fall back to the nearest tile.
	 * @return The waypoints, destination first, or null.
	 */
	private static List<int[]> clientTryMove(int[][] flags, int srcX, int srcZ, int dx, int dz, int locWidth,
			int locLength, boolean tryNearest) {
		int[][] bfsDirection = new int[SIZE][SIZE];
		int[][] bfsCost = new int[SIZE][SIZE];
		int[] bfsStepX = new int[4000];
		int[] bfsStepZ = new int[4000];
		for (int x = 0; x < SIZE; x++) {
			for (int z = 0; z < SIZE; z++) {
				bfsDirection[x][z] = 0;
				bfsCost[x][z] = 99999999;
			}
		}
		int x = srcX;
		int z = srcZ;
		bfsDirection[srcX][srcZ] = 99;
		bfsCost[srcX][srcZ] = 0;
		int steps = 0;
		int length = 0;
		bfsStepX[steps] = srcX;
		bfsStepZ[steps++] = srcZ;
		boolean arrived = false;
		int bufferSize = bfsStepX.length;
		while (length != steps) {
			x = bfsStepX[length];
			z = bfsStepZ[length];
			length = (length + 1) % bufferSize;
			if (x == dx && z == dz) {
				arrived = true;
				break;
			}
			if (locWidth != 0 && locLength != 0 && reachedLoc(flags, x, z, dx, dz, locWidth, locLength, 0)) {
				arrived = true;
				break;
			}
			int nextCost = bfsCost[x][z] + 1;
			if (x > 0 && bfsDirection[x - 1][z] == 0 && (flags[x - 1][z] & 0x1280108) == 0) {
				bfsStepX[steps] = x - 1;
				bfsStepZ[steps] = z;
				steps = (steps + 1) % bufferSize;
				bfsDirection[x - 1][z] = 2;
				bfsCost[x - 1][z] = nextCost;
			}
			if (x < SIZE - 1 && bfsDirection[x + 1][z] == 0 && (flags[x + 1][z] & 0x1280180) == 0) {
				bfsStepX[steps] = x + 1;
				bfsStepZ[steps] = z;
				steps = (steps + 1) % bufferSize;
				bfsDirection[x + 1][z] = 8;
				bfsCost[x + 1][z] = nextCost;
			}
			if (z > 0 && bfsDirection[x][z - 1] == 0 && (flags[x][z - 1] & 0x1280102) == 0) {
				bfsStepX[steps] = x;
				bfsStepZ[steps] = z - 1;
				steps = (steps + 1) % bufferSize;
				bfsDirection[x][z - 1] = 1;
				bfsCost[x][z - 1] = nextCost;
			}
			if (z < SIZE - 1 && bfsDirection[x][z + 1] == 0 && (flags[x][z + 1] & 0x1280120) == 0) {
				bfsStepX[steps] = x;
				bfsStepZ[steps] = z + 1;
				steps = (steps + 1) % bufferSize;
				bfsDirection[x][z + 1] = 4;
				bfsCost[x][z + 1] = nextCost;
			}
			if (x > 0 && z > 0 && bfsDirection[x - 1][z - 1] == 0 && (flags[x - 1][z - 1] & 0x128010e) == 0
					&& (flags[x - 1][z] & 0x1280108) == 0 && (flags[x][z - 1] & 0x1280102) == 0) {
				bfsStepX[steps] = x - 1;
				bfsStepZ[steps] = z - 1;
				steps = (steps + 1) % bufferSize;
				bfsDirection[x - 1][z - 1] = 3;
				bfsCost[x - 1][z - 1] = nextCost;
			}
			if (x < SIZE - 1 && z > 0 && bfsDirection[x + 1][z - 1] == 0 && (flags[x + 1][z - 1] & 0x1280183) == 0
					&& (flags[x + 1][z] & 0x1280180) == 0 && (flags[x][z - 1] & 0x1280102) == 0) {
				bfsStepX[steps] = x + 1;
				bfsStepZ[steps] = z - 1;
				steps = (steps + 1) % bufferSize;
				bfsDirection[x + 1][z - 1] = 9;
				bfsCost[x + 1][z - 1] = nextCost;
			}
			if (x > 0 && z < SIZE - 1 && bfsDirection[x - 1][z + 1] == 0 && (flags[x - 1][z + 1] & 0x1280138) == 0
					&& (flags[x - 1][z] & 0x1280108) == 0 && (flags[x][z + 1] & 0x1280120) == 0) {
				bfsStepX[steps] = x - 1;
				bfsStepZ[steps] = z + 1;
				steps = (steps + 1) % bufferSize;
				bfsDirection[x - 1][z + 1] = 6;
				bfsCost[x - 1][z + 1] = nextCost;
			}
			if (x < SIZE - 1 && z < SIZE - 1 && bfsDirection[x + 1][z + 1] == 0
					&& (flags[x + 1][z + 1] & 0x12801e0) == 0 && (flags[x + 1][z] & 0x1280180) == 0
					&& (flags[x][z + 1] & 0x1280120) == 0) {
				bfsStepX[steps] = x + 1;
				bfsStepZ[steps] = z + 1;
				steps = (steps + 1) % bufferSize;
				bfsDirection[x + 1][z + 1] = 12;
				bfsCost[x + 1][z + 1] = nextCost;
			}
		}
		if (!arrived) {
			if (tryNearest) {
				int min = 100;
				for (int padding = 1; padding < 2; padding++) {
					for (int px = dx - padding; px <= dx + padding; px++) {
						for (int pz = dz - padding; pz <= dz + padding; pz++) {
							if (px >= 0 && pz >= 0 && px < 104 && pz < 104 && bfsCost[px][pz] < min) {
								min = bfsCost[px][pz];
								x = px;
								z = pz;
								arrived = true;
							}
						}
					}
					if (arrived) {
						break;
					}
				}
			}
			if (!arrived) {
				return null;
			}
		}
		List<int[]> waypoints = new ArrayList<>();
		waypoints.add(new int[] { x, z });
		int dir = bfsDirection[x][z];
		int next = dir;
		while (x != srcX || z != srcZ) {
			if (next != dir) {
				dir = next;
				waypoints.add(new int[] { x, z });
			}
			if ((next & 2) != 0) {
				x++;
			} else if ((next & 8) != 0) {
				x--;
			}
			if ((next & 1) != 0) {
				z++;
			} else if ((next & 4) != 0) {
				z--;
			}
			next = bfsDirection[x][z];
		}
		return waypoints;
	}

	/**
	 * The client's {@code reachedLoc}.
	 */
	private static boolean reachedLoc(int[][] flags, int srcX, int srcZ, int dstX, int dstZ, int dstSizeX,
			int dstSizeZ, int interactionSides) {
		int maxX = dstX + dstSizeX - 1;
		int maxZ = dstZ + dstSizeZ - 1;
		if (srcX >= dstX && srcX <= maxX && srcZ >= dstZ && srcZ <= maxZ) {
			return true;
		} else if (srcX == dstX - 1 && srcZ >= dstZ && srcZ <= maxZ && (flags[srcX][srcZ] & 0x8) == 0
				&& (interactionSides & 8) == 0) {
			return true;
		} else if (srcX == maxX + 1 && srcZ >= dstZ && srcZ <= maxZ && (flags[srcX][srcZ] & 0x80) == 0
				&& (interactionSides & 2) == 0) {
			return true;
		} else if (srcZ == dstZ - 1 && srcX >= dstX && srcX <= maxX && (flags[srcX][srcZ] & 0x2) == 0
				&& (interactionSides & 4) == 0) {
			return true;
		}
		return srcZ == maxZ + 1 && srcX >= dstX && srcX <= maxX && (flags[srcX][srcZ] & 0x20) == 0
				&& (interactionSides & 1) == 0;
	}

	/**
	 * Compares the two searches on random maps.
	 */
	@Test
	public void testSameAsClient() {
		Random random = new Random(317);
		int compared = 0;
		int found = 0;
		for (int trial = 0; trial < 2000; trial++) {
			RegionRepository regions = new RegionRepository();
			for (int sx = 49; sx <= 51; sx++) {
				for (int sy = 49; sy <= 51; sy++) {
					regions.createSquare(sx, sy);
				}
			}
			CollisionMap collision = new CollisionMap(regions);
			Position source = new Position(3232 + random.nextInt(8), 3232 + random.nextInt(8));
			int baseX = source.getX() - SIZE / 2;
			int baseY = source.getY() - SIZE / 2;

			// a random scattering of walls, posts, objects and blocked floor near the start
			int density = 20 + random.nextInt(200);
			for (int i = 0; i < density; i++) {
				int x = source.getX() + random.nextInt(31) - 15;
				int y = source.getY() + random.nextInt(31) - 15;
				switch (random.nextInt(4)) {
					case 0 -> collision.addWall(x, y, 0, random.nextInt(4), random.nextInt(4), random.nextBoolean());
					case 1 -> collision.addObject(x, y, 0, 1 + random.nextInt(2), 1 + random.nextInt(2), random.nextInt(4),
							random.nextBoolean());
					case 2 -> collision.blockFloor(x, y, 0);
					default -> collision.addWall(x, y, 0, 2, random.nextInt(4), false);
				}
			}

			int[][] flags = new int[SIZE][SIZE];
			for (int x = 0; x < SIZE; x++) {
				for (int z = 0; z < SIZE; z++) {
					flags[x][z] = x == 0 || z == 0 || x == SIZE - 1 || z == SIZE - 1 ? 0xFFFFFF
							: collision.getFlags(baseX + x, baseY + z, 0);
				}
			}

			int dx = source.getX() + random.nextInt(25) - 12;
			int dy = source.getY() + random.nextInt(25) - 12;
			boolean character = random.nextBoolean();
			boolean nearest = !character && random.nextBoolean();
			PathFinder finder = new PathFinder(collision);
			List<Position> ours = character ? finder.findObject(source, dx, dy, 1, 1, 0)
					: finder.findTile(source, new Position(dx, dy), nearest);
			List<int[]> theirs = clientTryMove(flags, SIZE / 2, SIZE / 2, dx - baseX, dy - baseY, character ? 1 : 0,
					character ? 1 : 0, nearest);

			String where = "trial " + trial + ": " + source + " to " + dx + ", " + dy + (character ? " (character)" : "")
					+ (nearest ? " (nearest)" : "");
			if (theirs == null) {
				assertNull(ours, where);
			} else {
				Collections.reverse(theirs);
				List<Position> expected = new ArrayList<>();
				for (int[] waypoint : theirs) {
					expected.add(new Position(baseX + waypoint[0], baseY + waypoint[1]));
				}
				// the client's list ends with the start when it is already there; ours is empty
				if (expected.size() == 1 && expected.get(0).equals(source)) {
					expected.clear();
				}
				assertEquals(expected, ours, where);
				found++;
			}
			compared++;
		}
		assertEquals(2000, compared);
		assertTrue(found > 1000, "most searches find a path: " + found);
	}

}
