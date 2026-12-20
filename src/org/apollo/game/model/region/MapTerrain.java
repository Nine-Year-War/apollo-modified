package org.apollo.game.model.region;

/**
 * The terrain of a map square (64 by 64 tiles, on 4 planes), as decoded from
 * the cache: each tile's height, overlay, underlay and settings. The server
 * uses the settings (blocked tiles and bridges) for collision; the rest is
 * kept so the terrain is decoded exactly as the client decodes it.
 * <p>
 * Tiles are indexed by {@link #index(int, int, int)}.
 * @param baseX The x coordinate of the square's first tile.
 * @param baseY The y coordinate of the square's first tile.
 * @param settings Each tile's settings (see {@link #BLOCKED} and
 *     {@link #BRIDGE}).
 * @param heights Each tile's height, as the client works it out (negative is
 *     up).
 * @param overlays Each tile's overlay (floor decoration) id, or 0.
 * @param overlayShapes Each tile's overlay shape.
 * @param overlayRotations Each tile's overlay rotation.
 * @param underlays Each tile's underlay (ground) id, or 0.
 */
public record MapTerrain(int baseX, int baseY, byte[] settings, int[] heights, byte[] overlays, byte[] overlayShapes,
		byte[] overlayRotations, byte[] underlays) {

	/**
	 * The number of planes.
	 */
	public static final int PLANES = 4;

	/**
	 * The width and length of a map square, in tiles.
	 */
	public static final int SIZE = 64;

	/**
	 * The number of tiles in a map square, on all planes.
	 */
	public static final int TILES = PLANES * SIZE * SIZE;

	/**
	 * The setting of a tile that cannot be walked on.
	 */
	public static final int BLOCKED = 0x1;

	/**
	 * The setting, on plane 1, of a tile under a bridge: everything on plane 1
	 * there belongs to plane 0 (the bridge's deck), and everything below to
	 * no plane at all.
	 */
	public static final int BRIDGE = 0x2;

	/**
	 * Gets the index of a tile.
	 * @param plane The plane.
	 * @param x The x coordinate within the square, 0 to 63.
	 * @param y The y coordinate within the square, 0 to 63.
	 * @return The index.
	 */
	public static int index(int plane, int x, int y) {
		return (plane * SIZE + x) * SIZE + y;
	}

	/**
	 * Gets a tile's settings.
	 * @param plane The plane.
	 * @param x The x coordinate within the square.
	 * @param y The y coordinate within the square.
	 * @return The settings.
	 */
	public int settings(int plane, int x, int y) {
		return settings[index(plane, x, y)];
	}

	/**
	 * Gets a tile's height.
	 * @param plane The plane.
	 * @param x The x coordinate within the square.
	 * @param y The y coordinate within the square.
	 * @return The height.
	 */
	public int height(int plane, int x, int y) {
		return heights[index(plane, x, y)];
	}

	/**
	 * Gets whether a tile is under a bridge (see {@link #BRIDGE}).
	 * @param x The x coordinate within the square.
	 * @param y The y coordinate within the square.
	 * @return {@code true} if it is.
	 */
	public boolean isBridge(int x, int y) {
		return (settings(1, x, y) & BRIDGE) != 0;
	}

}
