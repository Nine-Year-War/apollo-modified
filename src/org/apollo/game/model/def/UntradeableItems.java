package org.apollo.game.model.def;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.BitSet;

/**
 * The items that cannot be traded: on the ground, only their owner ever sees
 * them. The cache does not say which they are, so they are read from a text
 * file (data/untradeable-items.txt) with a line per item:
 *
 * <pre>
 * id	name
 * </pre>
 *
 * separated by a tab. The name is only there for people reading the file.
 * Blank lines and lines starting with {@code #} are ignored. Items not listed
 * can be traded.
 */
public final class UntradeableItems {

	/**
	 * The items, by id. Replaced as a whole, never changed.
	 */
	private static volatile BitSet items = new BitSet();

	/**
	 * Reads the items, replacing any read before.
	 * @param reader The reader.
	 * @return The number of items read.
	 * @throws IOException If the items cannot be read, or a line does not
	 * start with an id.
	 */
	public static int load(Reader reader) throws IOException {
		BitSet loaded = new BitSet();
		BufferedReader lines = new BufferedReader(reader);
		String line;
		int number = 0;
		while ((line = lines.readLine()) != null) {
			number++;
			if (line.isBlank() || line.startsWith("#")) {
				continue;
			}
			try {
				loaded.set(Integer.parseInt(line.split("\t", 2)[0].trim()));
			} catch (NumberFormatException | IndexOutOfBoundsException e) {
				throw new IOException("Line " + number + " of the untradeable items does not start with an id: " + line, e);
			}
		}
		items = loaded;
		return loaded.cardinality();
	}

	/**
	 * Checks if an item cannot be traded.
	 * @param id The item's id.
	 * @return {@code true} if it cannot, {@code false} if it can.
	 */
	public static boolean contains(int id) {
		return items.get(id);
	}

	/**
	 * Forgets all items: every item can be traded.
	 */
	public static void clear() {
		items = new BitSet();
	}

	private UntradeableItems() {

	}

}
