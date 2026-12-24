package org.apollo.tools;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.fs.archive.Archive;
import org.apollo.util.ByteBufferUtil;

/**
 * Prints the interface components in a game cache, to find the ids content
 * needs (buttons, text lines, inventories).
 * <p>
 * Usage: {@code java -cp apollo.jar org.apollo.tools.InterfaceDumper <revision> [text | id]}
 * <ul>
 * <li>{@code 377}: every component of the cache in {@code data/fs/377}</li>
 * <li>{@code 377 "combat lvl"}: components whose text or option contains it</li>
 * <li>{@code 377 2423}: component 2423 and everything beneath it</li>
 * </ul>
 * Scripts are printed as their raw opcodes and operands: in the client's
 * interface scripts, opcode 8 reads the local player's combat level, and
 * opcodes 1 and 2 read a skill's current and base level.
 */
public final class InterfaceDumper {

	/**
	 * Component types, as the client defines them.
	 */
	private static final String[] TYPES = { "layer", "unused", "inventory", "rect", "text", "image", "model", "inventory-text", "spell" };

	/**
	 * A decoded component.
	 * @param id The id.
	 * @param parent The parent layer's id, or -1.
	 * @param type The type.
	 * @param optionType The type of its option (0 for none).
	 * @param text The text, if any.
	 * @param option The option, if any.
	 * @param scripts The interface scripts.
	 * @param comparators How each script's result is compared, as {type, value} pairs: the component is drawn
	 *     active when every comparison holds (types: the result is 1 equal to, 2 less than,
	 *     3 greater than or 4 not equal to the value).
	 * @param children The ids of its children, if it is a layer.
	 * @param positions The x and y of each child, relative to this layer.
	 * @param hidden Whether this layer starts hidden.
	 */
	public record Component(int id, int parent, int type, int optionType, String text, String option, int[][] scripts,
			int[][] comparators, int[] children, int[][] positions, boolean hidden) {

		@Override
		public String toString() {
			StringBuilder line = new StringBuilder();
			line.append(id).append(" parent=").append(parent).append(' ').append(type < TYPES.length ? TYPES[type] : "type" + type);
			if (!text.isEmpty()) {
				line.append(" text=\"").append(text).append('"');
			}
			if (!option.isEmpty() || optionType != 0) {
				line.append(" option(").append(optionType).append(")=\"").append(option).append('"');
			}
			for (int[] script : scripts) {
				line.append(" script=").append(Arrays.toString(script));
			}
			for (int[] comparator : comparators) {
				line.append(" when=").append(Arrays.toString(comparator));
			}
			if (hidden) {
				line.append(" hidden");
			}
			if (children.length > 0) {
				line.append(" children=").append(Arrays.toString(children));
			}
			return line.toString();
		}

	}

	/**
	 * The entry point of the tool.
	 * @param args The revision, and optionally a text filter or a component id.
	 * @throws Exception if the cache cannot be read.
	 */
	public static void main(String[] args) throws Exception {
		if (args.length < 1) {
			System.err.println("Usage: InterfaceDumper <revision> [text | id]");
			System.exit(1);
		}

		List<Component> components = load(new File("data/fs/" + args[0]));

		if (args.length == 1) {
			components.stream().filter(Objects::nonNull).forEach(System.out::println);
		} else if (args[1].matches("\\d+")) {
			printTree(components, Integer.parseInt(args[1]), "");
		} else {
			String filter = args[1].toLowerCase(Locale.ROOT);
			components.stream().filter(Objects::nonNull).filter(c -> c.text().toLowerCase(Locale.ROOT).contains(filter)
					|| c.option().toLowerCase(Locale.ROOT).contains(filter)).forEach(System.out::println);
		}
	}

	/**
	 * Loads every interface component from a cache.
	 * @param cache The cache's directory, such as {@code data/fs/377}.
	 * @return The components, indexed by id (missing ids are null).
	 * @throws Exception if the cache cannot be opened or read.
	 */
	public static List<Component> load(File cache) throws Exception {
		try (IndexedFileSystem fs = new IndexedFileSystem(cache, true)) {
			Archive archive = Archive.decode(fs.getFile(0, 3));
			return decode(archive.getEntry("data").getBuffer());
		}
	}

	/**
	 * Prints a component and its descendants.
	 * @param components The components, indexed by id.
	 * @param id The component's id.
	 * @param indent The indentation.
	 */
	private static void printTree(List<Component> components, int id, String indent) {
		printTree(components, id, indent, "");
	}

	/**
	 * Prints a component, at a position in its layer, and its descendants.
	 * @param components The components, indexed by id.
	 * @param id The component's id.
	 * @param indent The indentation.
	 * @param position The component's position in its layer, or an empty string.
	 */
	private static void printTree(List<Component> components, int id, String indent, String position) {
		Component component = id < components.size() ? components.get(id) : null;
		if (component == null) {
			System.out.println(indent + id + " (missing)");
			return;
		}
		System.out.println(indent + position + component);
		for (int i = 0; i < component.children().length; i++) {
			int[] at = component.positions()[i];
			printTree(components, component.children()[i], indent + "  ", "@" + at[0] + "," + at[1] + " ");
		}
	}

	/**
	 * Decodes the interface archive's {@code data} file.
	 * @param in The file.
	 * @return The components, indexed by id (missing ids are null).
	 */
	private static List<Component> decode(ByteBuffer in) {
		int count = u16(in);
		List<Component> components = new ArrayList<>(java.util.Collections.nCopies(count, (Component) null));
		int parent = -1;

		while (in.hasRemaining()) {
			int id = u16(in);
			if (id == 65535) {
				parent = u16(in);
				id = u16(in);
			}

			int type = u8(in);
			int optionType = u8(in);
			in.position(in.position() + 2 + 2 + 2 + 1); // content type, width, height, transparency
			int width = in.getShort(in.position() - 5) & 0xFFFF;
			int height = in.getShort(in.position() - 3) & 0xFFFF;
			if (u8(in) != 0) {
				u8(in); // hover delegate
			}

			int[][] comparators = new int[u8(in)][];
			for (int i = 0; i < comparators.length; i++) {
				comparators[i] = new int[] { u8(in), u16(in) };
			}

			int[][] scripts = new int[u8(in)][];
			for (int i = 0; i < scripts.length; i++) {
				scripts[i] = new int[u16(in)];
				for (int j = 0; j < scripts[i].length; j++) {
					scripts[i][j] = u16(in);
				}
			}

			int[] children = new int[0];
			int[][] positions = new int[0][];
			boolean hidden = false;
			if (type == 0) {
				u16(in); // scroll height
				hidden = u8(in) == 1;
				children = new int[u16(in)];
				positions = new int[children.length][];
				for (int i = 0; i < children.length; i++) {
					children[i] = u16(in);
					positions[i] = new int[] { in.getShort(), in.getShort() };
				}
			}
			if (type == 1) {
				u16(in);
				u8(in);
			}

			String text = "";
			if (type == 2) {
				in.position(in.position() + 6); // draggable, interactable, usable, replaces, margins
				for (int slot = 0; slot < 20; slot++) {
					if (u8(in) == 1) {
						in.getShort();
						in.getShort();
						string(in);
					}
				}
				List<String> options = new ArrayList<>();
				for (int i = 0; i < 5; i++) {
					String option = string(in);
					if (!option.isEmpty()) {
						options.add(option);
					}
				}
				text = "inventory " + width + "x" + height + (options.isEmpty() ? "" : " " + options);
			}
			if (type == 3) {
				u8(in); // filled
			}
			if (type == 4 || type == 1) {
				in.position(in.position() + 3); // centred, font, shadow
			}
			if (type == 4) {
				text = string(in);
				String active = string(in);
				if (!active.isEmpty()) {
					text += "\" active=\"" + active;
				}
			}
			if (type == 1 || type == 3 || type == 4) {
				in.getInt(); // colour
			}
			if (type == 3 || type == 4) {
				in.position(in.position() + 12); // active, hover and active hover colours
			}
			if (type == 5) {
				text = string(in);
				string(in);
			}
			if (type == 6) {
				for (int i = 0; i < 4; i++) {
					if (u8(in) != 0) {
						u8(in);
					}
				}
				in.position(in.position() + 6); // zoom, pitch, yaw
			}
			if (type == 7) {
				in.position(in.position() + 3 + 4 + 2 + 2 + 1); // centred, font, shadow, colour, margins, interactable
				List<String> options = new ArrayList<>();
				for (int i = 0; i < 5; i++) {
					String option = string(in);
					if (!option.isEmpty()) {
						options.add(option);
					}
				}
				text = "inventory text " + options;
			}

			String option = "";
			if (type == 8) {
				option = string(in);
			}
			if (optionType == 2 || type == 2) {
				String action = string(in);
				String name = string(in);
				u16(in);
				option = (action + " " + name).trim();
			}
			if (optionType == 1 || optionType == 4 || optionType == 5 || optionType == 6) {
				option = string(in);
			}

			if (id < components.size()) {
				components.set(id, new Component(id, parent, type, optionType, text, option, scripts, comparators, children, positions, hidden));
			}
		}
		components.removeIf(c -> c == null);
		List<Component> byId = new ArrayList<>(java.util.Collections.nCopies(count, (Component) null));
		components.forEach(c -> byId.set(c.id(), c));
		return byId;
	}

	/**
	 * Reads an unsigned byte.
	 * @param in The buffer.
	 * @return The value.
	 */
	private static int u8(ByteBuffer in) {
		return in.get() & 0xFF;
	}

	/**
	 * Reads an unsigned short.
	 * @param in The buffer.
	 * @return The value.
	 */
	private static int u16(ByteBuffer in) {
		return in.getShort() & 0xFFFF;
	}

	/**
	 * Reads a newline-terminated string.
	 * @param in The buffer.
	 * @return The string.
	 */
	private static String string(ByteBuffer in) {
		return ByteBufferUtil.readString(in);
	}

	/**
	 * Default private constructor to prevent instantiation.
	 */
	private InterfaceDumper() {

	}

}
