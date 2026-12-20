package org.apollo.game.model.def;

/**
 * An entry of the cache's map index: where the terrain and objects of a map
 * square (64 by 64 tiles) are stored.
 * @param x The map square's x coordinate (its first tile's x divided by 64).
 * @param y The map square's y coordinate (its first tile's y divided by 64).
 * @param terrainFile The file holding its terrain, in the maps index.
 * @param objectFile The file holding its objects, in the maps index.
 * @param preload Whether the client downloads it ahead of time (members
 *     areas are not).
 */
public record MapIndex(int x, int y, int terrainFile, int objectFile, boolean preload) {

	/**
	 * The width and length of a map square, in tiles.
	 */
	public static final int SIZE = 64;

	/**
	 * Gets the x coordinate of the map square's first tile.
	 * @return The x coordinate.
	 */
	public int baseX() {
		return x * SIZE;
	}

	/**
	 * Gets the y coordinate of the map square's first tile.
	 * @return The y coordinate.
	 */
	public int baseY() {
		return y * SIZE;
	}

}
