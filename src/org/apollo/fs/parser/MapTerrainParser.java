package org.apollo.fs.parser;

import java.io.IOException;
import java.nio.ByteBuffer;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.game.model.def.MapIndex;
import org.apollo.game.model.region.MapTerrain;
import org.apollo.util.CompressionUtil;

/**
 * Parses a map square's terrain file, as the client's scene builder reads it
 * ({@code readTiles}): for every plane, x and y, opcodes until a height:
 * <ul>
 * <li>0: the height is generated (from noise on plane 0, else 240 below the
 * plane under it), and the tile is done</li>
 * <li>1: an explicit height follows, and the tile is done</li>
 * <li>2 to 49: an overlay id follows, with its shape and rotation in the
 * opcode</li>
 * <li>50 to 81: the tile's settings, the opcode minus 49</li>
 * <li>82 and up: the underlay id, the opcode minus 81</li>
 * </ul>
 */
public final class MapTerrainParser {

	/**
	 * The cosine table the client's noise interpolates with.
	 */
	private static final int[] COSINE = new int[2048];

	static {
		for (int i = 0; i < COSINE.length; i++) {
			COSINE[i] = (int) (65536D * Math.cos(i * 0.0030679614999999999D));
		}
	}

	/**
	 * The indexed file system.
	 */
	private final IndexedFileSystem fs;

	/**
	 * Creates the terrain parser.
	 * @param fs The indexed file system.
	 */
	public MapTerrainParser(IndexedFileSystem fs) {
		this.fs = fs;
	}

	/**
	 * Parses a map square's terrain.
	 * @param square The map square.
	 * @return The terrain.
	 * @throws IOException If an I/O error occurs, or the file is not as long
	 * as its tiles.
	 */
	public MapTerrain parse(MapIndex square) throws IOException {
		ByteBuffer file = fs.getFile(4, square.terrainFile());
		byte[] compressed = new byte[file.remaining()];
		file.get(compressed);
		return parse(square.baseX(), square.baseY(), ByteBuffer.wrap(CompressionUtil.ungzip(compressed)));
	}

	/**
	 * Parses terrain from its uncompressed file.
	 * @param baseX The x coordinate of the square's first tile.
	 * @param baseY The y coordinate of the square's first tile.
	 * @param buffer The file.
	 * @return The terrain.
	 * @throws IOException If the file does not end where its tiles do.
	 */
	public static MapTerrain parse(int baseX, int baseY, ByteBuffer buffer) throws IOException {
		byte[] settings = new byte[MapTerrain.TILES];
		int[] heights = new int[MapTerrain.TILES];
		byte[] overlays = new byte[MapTerrain.TILES];
		byte[] shapes = new byte[MapTerrain.TILES];
		byte[] rotations = new byte[MapTerrain.TILES];
		byte[] underlays = new byte[MapTerrain.TILES];

		for (int plane = 0; plane < MapTerrain.PLANES; plane++) {
			for (int x = 0; x < MapTerrain.SIZE; x++) {
				for (int y = 0; y < MapTerrain.SIZE; y++) {
					int tile = MapTerrain.index(plane, x, y);
					int below = plane == 0 ? 0 : heights[MapTerrain.index(plane - 1, x, y)];
					while (true) {
						int opcode = buffer.get() & 0xFF;
						if (opcode == 0) {
							heights[tile] = plane == 0 ? -noise(932731 + baseX + x, 556238 + baseY + y) * 8 : below - 240;
							break;
						} else if (opcode == 1) {
							int height = buffer.get() & 0xFF;
							if (height == 1) {
								height = 0;
							}
							heights[tile] = plane == 0 ? -height * 8 : below - height * 8;
							break;
						} else if (opcode <= 49) {
							overlays[tile] = buffer.get();
							shapes[tile] = (byte) ((opcode - 2) / 4);
							rotations[tile] = (byte) ((opcode - 2) & 3);
						} else if (opcode <= 81) {
							settings[tile] = (byte) (opcode - 49);
						} else {
							underlays[tile] = (byte) (opcode - 81);
						}
					}
				}
			}
		}
		if (buffer.hasRemaining()) {
			throw new IOException("Terrain of the map square at " + baseX + ", " + baseY + " has " + buffer.remaining()
					+ " bytes after its last tile.");
		}
		return new MapTerrain(baseX, baseY, settings, heights, overlays, shapes, rotations, underlays);
	}

	/**
	 * Generates the height of a plane 0 tile without one, as the client does.
	 * @param x The tile's x coordinate, offset.
	 * @param y The tile's y coordinate, offset.
	 * @return The height, from 10 to 60.
	 */
	static int noise(int x, int y) {
		int value = (perlin(x + 45365, y + 91923, 4) - 128) + ((perlin(x + 10294, y + 37821, 2) - 128) >> 1)
				+ ((perlin(x, y, 1) - 128) >> 2);
		value = (int) (value * 0.3D) + 35;
		return Math.clamp(value, 10, 60);
	}

	/**
	 * Smooth noise at a scale.
	 * @param x The x coordinate.
	 * @param y The y coordinate.
	 * @param scale The scale, a power of two.
	 * @return The noise.
	 */
	private static int perlin(int x, int y, int scale) {
		int intX = x / scale;
		int intY = y / scale;
		int fracX = x & (scale - 1);
		int fracY = y & (scale - 1);
		int a = interpolate(smoothNoise(intX, intY), smoothNoise(intX + 1, intY), fracX, scale);
		int b = interpolate(smoothNoise(intX, intY + 1), smoothNoise(intX + 1, intY + 1), fracX, scale);
		return interpolate(a, b, fracY, scale);
	}

	/**
	 * Interpolates between two values along a cosine.
	 * @param a The first value.
	 * @param b The second value.
	 * @param x How far along, from 0 to the scale.
	 * @param scale The scale.
	 * @return The value.
	 */
	private static int interpolate(int a, int b, int x, int scale) {
		int f = (65536 - COSINE[(x * 1024) / scale]) >> 1;
		return ((a * (65536 - f)) >> 16) + ((b * f) >> 16);
	}

	/**
	 * Noise averaged with its neighbours.
	 * @param x The x coordinate.
	 * @param y The y coordinate.
	 * @return The noise.
	 */
	private static int smoothNoise(int x, int y) {
		int corners = noise2d(x - 1, y - 1) + noise2d(x + 1, y - 1) + noise2d(x - 1, y + 1) + noise2d(x + 1, y + 1);
		int sides = noise2d(x - 1, y) + noise2d(x + 1, y) + noise2d(x, y - 1) + noise2d(x, y + 1);
		return corners / 16 + sides / 8 + noise2d(x, y) / 4;
	}

	/**
	 * Pseudorandom noise from 0 to 255.
	 * @param x The x coordinate.
	 * @param y The y coordinate.
	 * @return The noise.
	 */
	private static int noise2d(int x, int y) {
		int n = x + y * 57;
		n = (n << 13) ^ n;
		return (((n * (n * n * 15731 + 789221) + 1376312589) & 0x7fffffff) >> 19) & 0xff;
	}

}
