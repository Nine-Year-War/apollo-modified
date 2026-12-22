package org.apollo.io.player.impl;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apollo.game.model.Appearance;
import org.apollo.game.model.Gender;
import org.apollo.game.model.Inventory;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.Skill;
import org.apollo.game.model.SkillSet;
import org.apollo.game.model.Player.PrivilegeLevel;
import org.apollo.io.player.PlayerLoader;
import org.apollo.io.player.PlayerLoaderResponse;
import org.apollo.net.codec.login.LoginConstants;
import org.apollo.security.PlayerCredentials;
import org.apollo.util.NameUtil;
import org.apollo.util.StreamUtil;

/**
 * A {@link PlayerLoader} implementation that loads data from a binary file.
 * @author Graham
 */
public final class BinaryPlayerLoader implements PlayerLoader {

	/**
	 * The default spawn position.
	 */
	private static final Position SPAWN_POSITION = new Position(3222, 3222);

	/**
	 * The directory the saves are kept in.
	 */
	private final Path directory;

	/**
	 * Creates a loader that reads saves from the saved games directory.
	 */
	public BinaryPlayerLoader() {
		this(BinaryPlayerUtil.SAVED_GAMES_DIRECTORY);
	}

	/**
	 * Creates a loader.
	 * @param directory The directory the saves are kept in.
	 */
	public BinaryPlayerLoader(Path directory) {
		this.directory = directory;
	}

	@Override
	public PlayerLoaderResponse loadPlayer(PlayerCredentials credentials) throws Exception {
		Path file = BinaryPlayerUtil.getFile(directory, credentials.getUsername());
		if (!Files.exists(file)) {
			return new PlayerLoaderResponse(LoginConstants.STATUS_OK, new Player(credentials, SPAWN_POSITION));
		}

		try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(Files.readAllBytes(file)))) {
			// read credentials and privileges
			String name = StreamUtil.readString(in);
			String pass = StreamUtil.readString(in);

			// "Mod Ash" and "mod_ash" are the same player; passwords ignore case,
			// as the game's did
			if (NameUtil.encodeBase37(name) != credentials.getEncodedUsername() || !pass.equalsIgnoreCase(credentials.getPassword())) {
				return new PlayerLoaderResponse(LoginConstants.STATUS_INVALID_CREDENTIALS);
			}

			PrivilegeLevel privilegeLevel = PrivilegeLevel.valueOf(in.readByte());
			boolean members = in.readBoolean();

			// read position
			int x = in.readUnsignedShort();
			int y = in.readUnsignedShort();
			int height = in.readUnsignedByte();

			// read appearance
			boolean designedCharacter = in.readBoolean();

			int genderIntValue = in.readUnsignedByte();
			Gender gender = genderIntValue == Gender.MALE.toInteger() ? Gender.MALE : Gender.FEMALE;
			int[] style = new int[7];
			for (int i = 0; i < style.length; i++) {
				style[i] = in.readUnsignedByte();
			}
			int[] colors = new int[5];
			for (int i = 0; i < colors.length; i++) {
				colors[i] = in.readUnsignedByte();
			}

			Player p = new Player(credentials, new Position(x, y, height));
			p.setPrivilegeLevel(privilegeLevel);
			p.setMembers(members);
			p.setDesignedCharacter(designedCharacter);
			p.setAppearance(new Appearance(gender, style, colors));

			// read inventories
			readInventory(in, p.getInventory());
			readInventory(in, p.getEquipment());
			readInventory(in, p.getBank());

			// read skills
			int size = in.readUnsignedByte();
			SkillSet skills = p.getSkillSet();
			skills.stopFiringEvents();
			try {
				for (int i = 0; i < size; i++) {
					int level = in.readUnsignedByte();
					double experience = in.readDouble();
					skills.setSkill(i, new Skill(experience, level, SkillSet.getLevelForExperience(experience)));
				}
			} finally {
				skills.startFiringEvents();
			}

			readAttributes(in, p);

			return new PlayerLoaderResponse(LoginConstants.STATUS_OK, p);
		}
	}

	/**
	 * Reads the player's saved attributes, written by
	 * {@link BinaryPlayerSaver}. Files saved before attributes were added end
	 * before this section, and have none.
	 * @param in The input stream.
	 * @param player The player.
	 * @throws IOException if an I/O error occurs.
	 */
	private void readAttributes(DataInputStream in, Player player) throws IOException {
		int count;
		try {
			count = in.readUnsignedShort();
		} catch (EOFException e) {
			return;
		}

		for (int i = 0; i < count; i++) {
			String name = StreamUtil.readString(in);
			int type = in.readUnsignedByte();
			Object value = switch (type) {
				case BinaryPlayerUtil.ATTRIBUTE_INTEGER -> in.readLong();
				case BinaryPlayerUtil.ATTRIBUTE_BOOLEAN -> in.readBoolean();
				case BinaryPlayerUtil.ATTRIBUTE_STRING -> StreamUtil.readString(in);
				default -> throw new IOException("unknown attribute type " + type + " for " + name);
			};
			player.setAttribute(name, value);
		}
	}

	/**
	 * Reads an inventory from the input stream.
	 * @param in The input stream.
	 * @param inventory The inventory.
	 * @throws IOException if an I/O error occurs.
	 */
	private void readInventory(DataInputStream in, Inventory inventory) throws IOException {
		int capacity = in.readUnsignedShort();

		inventory.stopFiringEvents();
		try {
			for (int slot = 0; slot < capacity; slot++) {
				int id = in.readUnsignedShort();
				int amount = in.readInt();
				if (id != 0) {
					inventory.set(slot, new Item(id - 1, amount));
				} else {
					inventory.reset(slot);
				}
			}
		} finally {
			inventory.startFiringEvents();
		}
	}

}
