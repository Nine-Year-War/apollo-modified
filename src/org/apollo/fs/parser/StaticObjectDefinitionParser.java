package org.apollo.fs.parser;

import java.io.IOException;
import java.nio.ByteBuffer;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.fs.archive.Archive;
import org.apollo.game.model.def.StaticObjectDefinition;
import org.apollo.util.ByteBufferUtil;

/**
 * Parses the object ("loc") definitions in the config archive's
 * {@code loc.dat}, indexed by {@code loc.idx}, as the client does: every
 * attribute code is read, including those the server does not keep, and an
 * unknown code is an error, since the client would read the rest of the
 * definition wrongly.
 */
public final class StaticObjectDefinitionParser {

	/**
	 * The indexed file system.
	 */
	private final IndexedFileSystem fs;

	/**
	 * Creates the object definition parser.
	 * @param fs The indexed file system.
	 */
	public StaticObjectDefinitionParser(IndexedFileSystem fs) {
		this.fs = fs;
	}

	/**
	 * Parses the object definitions.
	 * @return The definitions, indexed by id.
	 * @throws IOException If an I/O error occurs, or a definition has an
	 * unknown attribute code.
	 */
	public StaticObjectDefinition[] parse() throws IOException {
		Archive config = Archive.decode(fs.getFile(0, 2));
		return parse(config.getEntry("loc.idx").getBuffer(), config.getEntry("loc.dat").getBuffer());
	}

	/**
	 * Parses the object definitions from their index and data files.
	 * @param idx The index ({@code loc.idx}).
	 * @param dat The data ({@code loc.dat}).
	 * @return The definitions, indexed by id.
	 * @throws IOException If a definition has an unknown attribute code.
	 */
	static StaticObjectDefinition[] parse(ByteBuffer idx, ByteBuffer dat) throws IOException {
		int count = idx.getShort() & 0xFFFF;
		StaticObjectDefinition[] definitions = new StaticObjectDefinition[count];
		int offset = 2;
		for (int id = 0; id < count; id++) {
			dat.position(offset);
			offset += idx.getShort() & 0xFFFF;
			definitions[id] = parseDefinition(id, dat);
		}
		return definitions;
	}

	/**
	 * Parses a single definition.
	 * @param id The object's id.
	 * @param buffer The buffer, at the definition.
	 * @return The definition.
	 * @throws IOException If the definition has an unknown attribute code.
	 */
	private static StaticObjectDefinition parseDefinition(int id, ByteBuffer buffer) throws IOException {
		StaticObjectDefinition definition = new StaticObjectDefinition(id);
		int interactive = -1;
		boolean hasModels = false;
		int firstModelType = -1; // -1: no model types given
		boolean modelsRead = false;
		boolean optionsRead = false; // the client counts "hidden" options here too

		while (true) {
			int code = buffer.get() & 0xFF;
			if (code == 0) {
				break;
			} else if (code == 1) {
				int count = buffer.get() & 0xFF;
				if (count > 0) {
					// the client keeps the first set of models and skips any later one
					for (int i = 0; i < count; i++) {
						buffer.getShort();
						int type = buffer.get() & 0xFF;
						if (i == 0 && !modelsRead) {
							firstModelType = type;
						}
					}
					if (!modelsRead) {
						hasModels = true;
						modelsRead = true;
					}
				}
			} else if (code == 2) {
				definition.setName(ByteBufferUtil.readString(buffer));
			} else if (code == 3) {
				definition.setDescription(ByteBufferUtil.readString(buffer));
			} else if (code == 5) {
				int count = buffer.get() & 0xFF;
				if (count > 0) {
					buffer.position(buffer.position() + count * 2);
					if (!modelsRead) {
						hasModels = true;
						firstModelType = -1; // models without types
						modelsRead = true;
					}
				}
			} else if (code == 14) {
				definition.setWidth(buffer.get() & 0xFF);
			} else if (code == 15) {
				definition.setLength(buffer.get() & 0xFF);
			} else if (code == 17) {
				definition.setSolid(false);
			} else if (code == 18) {
				definition.setImpenetrable(false);
			} else if (code == 19) {
				interactive = buffer.get() & 0xFF;
				if (interactive == 1) {
					definition.setInteractive(true);
				}
			} else if (code == 21 || code == 22 || code == 23 || code == 62 || code == 64 || code == 73) {
				// adjust to terrain, dynamic, occludes, invert, no shadow, important: drawing only
			} else if (code == 24 || code == 60 || code == 65 || code == 66 || code == 67 || code == 68
					|| code == 70 || code == 71 || code == 72) {
				buffer.getShort(); // animation, map icons, scale and translation
			} else if (code == 28 || code == 29 || code == 39) {
				buffer.get(); // decoration offset, lighting
			} else if (code >= 30 && code < 39) {
				String option = ByteBufferUtil.readString(buffer);
				definition.setOption(code - 30, option.equalsIgnoreCase("hidden") ? null : option);
				optionsRead = true;
			} else if (code == 40) {
				int count = buffer.get() & 0xFF;
				buffer.position(buffer.position() + count * 4); // recolours
			} else if (code == 69) {
				definition.setInteractionSides(buffer.get() & 0xFF);
			} else if (code == 74) {
				definition.setDecorative(true);
			} else if (code == 75) {
				buffer.get(); // supports items
			} else if (code == 77) {
				buffer.getShort(); // varbit
				buffer.getShort(); // varp
				int count = buffer.get() & 0xFF;
				buffer.position(buffer.position() + (count + 1) * 2); // the objects it can change into
			} else {
				throw new IOException("Unknown attribute code " + code + " in object definition " + id + ".");
			}
		}

		// without code 19, an object is interactive if its first model is of
		// type 10 (or its models have no types), or it has any option code
		if (interactive == -1) {
			definition.setInteractive(hasModels && (firstModelType == -1 || firstModelType == 10) || optionsRead);
		}
		if (definition.isDecorative()) {
			definition.setSolid(false);
			definition.setImpenetrable(false);
		}
		return definition;
	}

}
