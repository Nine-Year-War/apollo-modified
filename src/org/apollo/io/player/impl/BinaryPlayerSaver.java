package org.apollo.io.player.impl;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

import org.apollo.game.model.Appearance;
import org.apollo.game.model.Inventory;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.SavedAttributes;
import org.apollo.game.model.Skill;
import org.apollo.game.model.SkillSet;
import org.apollo.io.player.PlayerSave;
import org.apollo.io.player.PlayerSaver;
import org.apollo.security.PasswordHash;
import org.apollo.util.StreamUtil;

/**
 * A {@link PlayerSaver} implementation that saves player data to a binary
 * file, one for each player, read by {@link BinaryPlayerLoader}.
 * @author Graham
 */
public final class BinaryPlayerSaver implements PlayerSaver {

	/**
	 * About how big a save is, in bytes.
	 */
	private static final int TYPICAL_SIZE = 4096;

	/**
	 * The directory the saves are kept in.
	 */
	private final Path directory;

	/**
	 * Creates a saver that keeps saves in the saved games directory.
	 */
	public BinaryPlayerSaver() {
		this(BinaryPlayerUtil.SAVED_GAMES_DIRECTORY);
	}

	/**
	 * Creates a saver.
	 * @param directory The directory to keep saves in.
	 */
	public BinaryPlayerSaver(Path directory) {
		this.directory = directory;
	}

	@Override
	public PlayerSave capture(Player player) throws IOException {
		Path file = BinaryPlayerUtil.getFile(directory, player.getName());
		byte[] save = encode(player);
		return () -> BinaryPlayerUtil.write(file, save);
	}

	/**
	 * Encodes a player.
	 * @param player The player.
	 * @return The contents of their file.
	 * @throws IOException if an I/O error occurs.
	 */
	private byte[] encode(Player player) throws IOException {
		PasswordHash passwordHash = player.getPasswordHash();
		if (passwordHash == null) {
			throw new IllegalStateException(player + " has no password: they could not log in again");
		}

		ByteArrayOutputStream bytes = new ByteArrayOutputStream(TYPICAL_SIZE);
		try (DataOutputStream out = new DataOutputStream(bytes)) {
			out.writeInt(BinaryPlayerUtil.MAGIC);
			out.writeShort(BinaryPlayerUtil.FORMAT);

			// write credentials and privileges
			StreamUtil.writeString(out, player.getName());
			passwordHash.write(out);
			out.writeByte(player.getPrivilegeLevel().toInteger());
			out.writeBoolean(player.isMembers());

			// write position
			Position position = player.getPosition();
			out.writeShort(position.getX());
			out.writeShort(position.getY());
			out.writeByte(position.getHeight());

			// write appearance
			out.writeBoolean(player.hasDesignedCharacter());
			Appearance appearance = player.getAppearance();
			out.writeByte(appearance.getGender().toInteger());
			int[] style = appearance.getStyle();
			for (int i = 0; i < style.length; i++) {
				out.writeByte(style[i]);
			}
			int[] colors = appearance.getColors();
			for (int i = 0; i < colors.length; i++) {
				out.writeByte(colors[i]);
			}
			// write inventories
			writeInventory(out, player.getInventory());
			writeInventory(out, player.getEquipment());
			writeInventory(out, player.getBank());

			// write skills
			SkillSet skills = player.getSkillSet();
			out.writeByte(skills.size());
			for (int i = 0; i < skills.size(); i++) {
				Skill skill = skills.getSkill(i);
				out.writeByte(skill.getCurrentLevel());
				out.writeDouble(skill.getExperience());
			}

			writeAttributes(out, player);
		}
		return bytes.toByteArray();
	}

	/**
	 * Writes the player's saved attributes (see {@link SavedAttributes}): a
	 * count, then each name, type and value.
	 * @param out The output stream.
	 * @param player The player.
	 * @throws IOException if an I/O error occurs.
	 */
	private void writeAttributes(DataOutputStream out, Player player) throws IOException {
		Map<String, Object> saved = new TreeMap<>();
		for (String name : SavedAttributes.names()) {
			Object value = player.getAttribute(name);
			if (value instanceof Number || value instanceof Boolean || value instanceof String) {
				saved.put(name, value);
			}
		}

		out.writeShort(saved.size());
		for (Map.Entry<String, Object> entry : saved.entrySet()) {
			StreamUtil.writeString(out, entry.getKey());
			Object value = entry.getValue();
			if (value instanceof Number number) {
				out.writeByte(BinaryPlayerUtil.ATTRIBUTE_INTEGER);
				out.writeLong(number.longValue());
			} else if (value instanceof Boolean bool) {
				out.writeByte(BinaryPlayerUtil.ATTRIBUTE_BOOLEAN);
				out.writeBoolean(bool);
			} else {
				out.writeByte(BinaryPlayerUtil.ATTRIBUTE_STRING);
				StreamUtil.writeString(out, (String) value);
			}
		}
	}

	/**
	 * Writes an inventory to the specified output stream.
	 * @param out The output stream.
	 * @param inventory The inventory.
	 * @throws IOException if an I/O error occurs.
	 */
	private void writeInventory(DataOutputStream out, Inventory inventory) throws IOException {
		int capacity = inventory.capacity();
		out.writeShort(capacity);

		for (int slot = 0; slot < capacity; slot++) {
			Item item = inventory.get(slot);
			if (item != null) {
				out.writeShort(item.getId() + 1);
				out.writeInt(item.getAmount());
			} else {
				out.writeShort(0);
				out.writeInt(0);
			}
		}
	}

}
