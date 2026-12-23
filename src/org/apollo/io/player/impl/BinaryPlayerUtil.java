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
 * <p>
 * A player's file starts with {@link #MAGIC} and the number of its format, a
 * short. The formats so far:
 * <ul>
 *   <li>0, before 1.0.6: no magic and no number. The name, the password as it
 *   was typed, rank, membership, position, appearance, inventories, skills,
 *   and, from 1.0.4, saved attributes.</li>
 *   <li>1, from 1.0.6: the same after the magic and number, but for a
 *   {@link org.apollo.security.PasswordHash} in place of the password; the
 *   attributes are always there.</li>
 * </ul>
 * To change it: raise {@link #FORMAT}, write the new format in
 * {@link BinaryPlayerSaver}, and have {@link BinaryPlayerLoader} read what was
 * added only from files that have it, with something sensible for those that
 * do not. Players' files are read in the format they have and written in the
 * newest, so each converts when its player logs in, whichever it had. Many
 * things need none of that: whatever fits in a number, a flag or some text can
 * be a saved attribute (see {@link org.apollo.game.model.SavedAttributes}).
 * @author Graham
 */
final class BinaryPlayerUtil {

	/**
	 * The saved games directory.
	 */
	static final Path SAVED_GAMES_DIRECTORY = Path.of("data", "savedGames");

	/**
	 * What a file with a format number starts with. The first byte cannot be
	 * the first of a name, which is what older files start with.
	 */
	static final int MAGIC = 0xFF << 24 | 'A' << 16 | 'P' << 8 | 'O';

	/**
	 * The first format with a number, and with the password hashed.
	 */
	static final int FORMAT_HASHED_PASSWORD = 1;

	/**
	 * The format files are written in: the newest.
	 */
	static final int FORMAT = FORMAT_HASHED_PASSWORD;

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
