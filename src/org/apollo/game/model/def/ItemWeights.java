package org.apollo.game.model.def;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

/**
 * The weights of items, in kilograms, which slow the draining of run energy
 * down or speed it up. They are read from a text file (data/item-weights.txt)
 * with a line per item:
 *
 * <pre>
 * id	carried	worn	name
 * </pre>
 *
 * separated by tabs, where worn is the weight when equipped if it differs
 * (boots of lightness weigh less than nothing when worn) or {@code -} if it is
 * the same. The name is only there for people reading the file. Blank lines
 * and lines starting with {@code #} are ignored. Items not listed weigh
 * nothing.
 */
public final class ItemWeights {

	/**
	 * An item's weight when carried and when worn.
	 */
	private record Weight(double carried, double worn) {

	}

	/**
	 * The weights, by item id. Replaced as a whole, never changed.
	 */
	private static volatile Map<Integer, Weight> weights = Map.of();

	/**
	 * Reads the weights, replacing any read before.
	 * @param reader The reader.
	 * @return The number of items read.
	 * @throws IOException If the weights cannot be read, or a line is not in
	 * the format described above.
	 */
	public static int load(Reader reader) throws IOException {
		Map<Integer, Weight> loaded = new HashMap<>();
		BufferedReader lines = new BufferedReader(reader);
		String line;
		int number = 0;
		while ((line = lines.readLine()) != null) {
			number++;
			if (line.isBlank() || line.startsWith("#")) {
				continue;
			}

			String[] columns = line.split("\t");
			if (columns.length < 3) {
				throw new IOException("Line " + number + " of the item weights has fewer than 3 columns.");
			}
			try {
				int id = Integer.parseInt(columns[0].trim());
				double carried = Double.parseDouble(columns[1].trim());
				String worn = columns[2].trim();
				loaded.put(id, new Weight(carried, worn.equals("-") ? carried : Double.parseDouble(worn)));
			} catch (NumberFormatException e) {
				throw new IOException("Line " + number + " of the item weights is not a number: " + line, e);
			}
		}
		weights = Map.copyOf(loaded);
		return loaded.size();
	}

	/**
	 * Gets the weight of an item when it is carried. Notes are not listed in
	 * the file, so they weigh nothing.
	 * @param id The item's id.
	 * @return The weight, in kilograms.
	 */
	public static double carried(int id) {
		Weight weight = weights.get(id);
		return weight == null ? 0 : weight.carried;
	}

	/**
	 * Gets the weight of an item when it is worn.
	 * @param id The item's id.
	 * @return The weight, in kilograms.
	 */
	public static double worn(int id) {
		Weight weight = weights.get(id);
		return weight == null ? 0 : weight.worn;
	}

	/**
	 * Forgets all weights.
	 */
	public static void clear() {
		weights = Map.of();
	}

	private ItemWeights() {

	}

}
