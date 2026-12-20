package org.apollo.fs.parser;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.game.model.Position;
import org.apollo.game.model.def.MapIndex;
import org.apollo.game.model.obj.ObjectType;
import org.apollo.game.model.obj.StaticObject;
import org.apollo.util.CompressionUtil;

/**
 * Parses a map square's object file, as the client's scene builder reads it
 * ({@code readLocs}): object ids as increasing deltas, and for each id its
 * placements as increasing deltas of a packed position (plane, x and y within
 * the square), each followed by a byte of type and rotation. Both are
 * "smart" numbers: one byte under 128, else two.
 */
public final class MapObjectParser {

	/**
	 * The indexed file system.
	 */
	private final IndexedFileSystem fs;

	/**
	 * Creates the object parser.
	 * @param fs The indexed file system.
	 */
	public MapObjectParser(IndexedFileSystem fs) {
		this.fs = fs;
	}

	/**
	 * Parses a map square's objects.
	 * @param square The map square.
	 * @return The objects, in the file's order (by id).
	 * @throws IOException If an I/O error occurs.
	 */
	public List<StaticObject> parse(MapIndex square) throws IOException {
		ByteBuffer file = fs.getFile(4, square.objectFile());
		byte[] compressed = new byte[file.remaining()];
		file.get(compressed);
		return parse(square.baseX(), square.baseY(), ByteBuffer.wrap(CompressionUtil.ungzip(compressed)));
	}

	/**
	 * Parses objects from their uncompressed file.
	 * @param baseX The x coordinate of the square's first tile.
	 * @param baseY The y coordinate of the square's first tile.
	 * @param buffer The file.
	 * @return The objects, in the file's order (by id).
	 */
	public static List<StaticObject> parse(int baseX, int baseY, ByteBuffer buffer) {
		List<StaticObject> objects = new ArrayList<>();
		int id = -1;
		int idOffset;
		while ((idOffset = smart(buffer)) != 0) {
			id += idOffset;
			int packed = 0;
			int positionOffset;
			while ((positionOffset = smart(buffer)) != 0) {
				packed += positionOffset - 1;
				int y = packed & 0x3F;
				int x = (packed >> 6) & 0x3F;
				int plane = packed >> 12;
				int attributes = buffer.get() & 0xFF;
				objects.add(new StaticObject(id, new Position(baseX + x, baseY + y, plane), ObjectType.valueOf(attributes >> 2),
						attributes & 3));
			}
		}
		return objects;
	}

	/**
	 * Reads an unsigned "smart": a byte under 128, else a short minus 32768.
	 * @param buffer The buffer.
	 * @return The value.
	 */
	private static int smart(ByteBuffer buffer) {
		int peek = buffer.get(buffer.position()) & 0xFF;
		return peek < 128 ? buffer.get() & 0xFF : (buffer.getShort() & 0xFFFF) - 32768;
	}

}
