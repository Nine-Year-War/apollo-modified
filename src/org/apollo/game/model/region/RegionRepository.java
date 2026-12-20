package org.apollo.game.model.region;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.apollo.game.model.Position;

/**
 * The regions of the map, created for each map square (64 by 64 tiles) the
 * cache has. Lookups are by tile coordinates through two arrays (map square,
 * then region), with no hashing or boxing: the pathfinder makes thousands of
 * them a tick.
 * @author Graham
 */
public final class RegionRepository {

	/**
	 * The number of map squares along each axis: the map index stores a
	 * square's coordinates in a byte each.
	 */
	private static final int SQUARES = 256;

	/**
	 * The number of regions along each axis of a map square.
	 */
	private static final int REGIONS_PER_SQUARE = 64 / Region.REGION_SIZE;

	/**
	 * Each map square's regions, indexed by {@code x * REGIONS_PER_SQUARE + y},
	 * or null where the cache has no square.
	 */
	private final Region[][] squares = new Region[SQUARES * SQUARES][];

	/**
	 * The number of map squares.
	 */
	private int squareCount;

	/**
	 * Gets the region a tile is in.
	 * @param x The tile's x coordinate.
	 * @param y The tile's y coordinate.
	 * @return The region, or null if there is no map there.
	 */
	public Region get(int x, int y) {
		if (x < 0 || y < 0 || x >= SQUARES * 64 || y >= SQUARES * 64) {
			return null;
		}
		Region[] square = squares[(x >> 6) * SQUARES + (y >> 6)];
		return square == null ? null : square[(x >> 3 & 7) * REGIONS_PER_SQUARE + (y >> 3 & 7)];
	}

	/**
	 * Gets the region a position is in.
	 * @param position The position.
	 * @return The region, or null if there is no map there.
	 */
	public Region get(Position position) {
		return get(position.getX(), position.getY());
	}

	/**
	 * Gets a region by its coordinates.
	 * @param coordinates The coordinates.
	 * @return The region, or null if there is no map there.
	 */
	public Region get(RegionCoordinates coordinates) {
		return get(coordinates.getAbsoluteX(), coordinates.getAbsoluteY());
	}

	/**
	 * Creates the regions of a map square, if they do not exist.
	 * @param squareX The square's x coordinate (its first tile's x / 64).
	 * @param squareY The square's y coordinate.
	 */
	public void createSquare(int squareX, int squareY) {
		int index = squareX * SQUARES + squareY;
		if (squares[index] != null) {
			return;
		}
		Region[] regions = new Region[REGIONS_PER_SQUARE * REGIONS_PER_SQUARE];
		for (int x = 0; x < REGIONS_PER_SQUARE; x++) {
			for (int y = 0; y < REGIONS_PER_SQUARE; y++) {
				RegionCoordinates coordinates = new RegionCoordinates(squareX * REGIONS_PER_SQUARE + x,
						squareY * REGIONS_PER_SQUARE + y);
				regions[x * REGIONS_PER_SQUARE + y] = new Region(coordinates);
			}
		}
		squares[index] = regions;
		squareCount++;
	}

	/**
	 * Removes every region, as if no map had been loaded.
	 */
	public void clear() {
		Arrays.fill(squares, null);
		squareCount = 0;
	}

	/**
	 * Gets whether any map has been loaded. Until one is, collision is not
	 * checked (see {@link CollisionMap}).
	 * @return {@code true} if a map has been loaded.
	 */
	public boolean isLoaded() {
		return squareCount > 0;
	}

	/**
	 * Gets the number of map squares.
	 * @return The number of map squares.
	 */
	public int getSquareCount() {
		return squareCount;
	}

	/**
	 * Gets every region.
	 * @return The regions.
	 */
	public List<Region> getRegions() {
		List<Region> regions = new ArrayList<>(squareCount * REGIONS_PER_SQUARE * REGIONS_PER_SQUARE);
		for (Region[] square : squares) {
			if (square != null) {
				regions.addAll(List.of(square));
			}
		}
		return regions;
	}

}
