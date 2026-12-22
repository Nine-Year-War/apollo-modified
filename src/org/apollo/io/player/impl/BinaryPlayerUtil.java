package org.apollo.io.player.impl;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

import org.apollo.util.NameUtil;

/**
 * A utility class with common functionality used by the binary player loader/
 * savers.
 * @author Graham
 */
final class BinaryPlayerUtil {

	/**
	 * The saved games directory.
	 */
	static final Path SAVED_GAMES_DIRECTORY = Path.of("data", "savedGames");

	/**
	 * The type codes of saved attribute values.
	 */
	static final int ATTRIBUTE_INTEGER = 0, ATTRIBUTE_BOOLEAN = 1, ATTRIBUTE_STRING = 2;

	/**
	 * Gets the file for the specified player. Names that are the same player
	 * ("mod ash", "Mod_Ash") have the same file.
	 * @param directory The directory saves are kept in.
	 * @param name The name of the player.
	 * @return The file.
	 */
	static Path getFile(Path directory, String name) {
		return directory.resolve(NameUtil.decodeBase37(NameUtil.encodeBase37(name)) + ".dat");
	}

	/**
	 * Writes a file whole, or not at all: to a temporary file beside it, which
	 * takes its place in one step once it is safely on the disk.
	 * @param file The file.
	 * @param data What it is to hold.
	 * @throws IOException if an I/O error occurs; the file is as it was.
	 */
	static void write(Path file, byte[] data) throws IOException {
		Files.createDirectories(file.getParent());
		Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
		try (FileChannel out = FileChannel.open(temporary, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
				StandardOpenOption.WRITE)) {
			ByteBuffer buffer = ByteBuffer.wrap(data);
			while (buffer.hasRemaining()) {
				out.write(buffer);
			}
			out.force(true);
		}
		Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
	}

	/**
	 * Default private constructor to prevent instantiation.
	 */
	private BinaryPlayerUtil() {

	}

}
