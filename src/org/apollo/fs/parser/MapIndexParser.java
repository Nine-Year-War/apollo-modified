package org.apollo.fs.parser;

import java.io.IOException;
import java.nio.ByteBuffer;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.fs.archive.Archive;
import org.apollo.game.model.def.MapIndex;

/**
 * Parses the map index: the {@code map_index} file of the version list
 * archive, 7 bytes per map square (its coordinates, its terrain and object
 * files, and whether it is preloaded), as the client's on-demand fetcher
 * reads it.
 */
public final class MapIndexParser {

	/**
	 * The indexed file system.
	 */
	private final IndexedFileSystem fs;

	/**
	 * Creates the map index parser.
	 * @param fs The indexed file system.
	 */
	public MapIndexParser(IndexedFileSystem fs) {
		this.fs = fs;
	}

	/**
	 * Parses the map index.
	 * @return The map squares, in the order of the index.
	 * @throws IOException If an I/O error occurs.
	 */
	public MapIndex[] parse() throws IOException {
		Archive versions = Archive.decode(fs.getFile(0, 5));
		return parse(versions.getEntry("map_index").getBuffer());
	}

	/**
	 * Parses the map index from its file.
	 * @param buffer The {@code map_index} file.
	 * @return The map squares, in the order of the index.
	 */
	static MapIndex[] parse(ByteBuffer buffer) {
		MapIndex[] squares = new MapIndex[buffer.remaining() / 7];
		for (int i = 0; i < squares.length; i++) {
			int square = buffer.getShort() & 0xFFFF;
			int terrain = buffer.getShort() & 0xFFFF;
			int objects = buffer.getShort() & 0xFFFF;
			boolean preload = buffer.get() != 0;
			squares[i] = new MapIndex(square >> 8, square & 0xFF, terrain, objects, preload);
		}
		return squares;
	}

}
