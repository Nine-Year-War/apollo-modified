package org.apollo.io.player.impl;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HexFormat;

import org.apollo.game.GameConstants;
import org.apollo.game.model.Gender;
import org.apollo.game.model.Inventory;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Player.PrivilegeLevel;
import org.apollo.game.model.Position;
import org.apollo.game.model.SavedAttributes;
import org.apollo.game.model.Skill;
import org.apollo.game.model.SkillSet;
import org.apollo.game.model.def.ItemDefinition;
import org.apollo.io.player.PlayerLoaderResponse;
import org.apollo.net.codec.login.LoginConstants;
import org.apollo.security.PasswordHash;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests players' files: that every format there has been can still be read,
 * that an old file loses nothing by becoming a new one, and that a file that
 * cannot be read properly is not read at all.
 * <p>
 * The old formats are written here byte by byte, as the servers of the time
 * wrote them. Never change that code: players' files will not change with it.
 * For a new format, add its own.
 */
public final class TestBinaryPlayerFiles {

	/**
	 * The password of every player here.
	 */
	private static final String PASSWORD = "Hunter2 x";

	/**
	 * A saved attribute of each type, and one that is nothing any plugin has
	 * registered.
	 */
	private static final String NUMBER = "test.number", FLAG = "test.flag", TEXT = "test.text", FORGOTTEN = "test.no_plugin";

	/**
	 * Where the files are kept.
	 */
	@TempDir
	Path saves;

	/**
	 * Makes items, and registers the attributes a plugin would.
	 */
	@BeforeEach
	public void setUp() {
		ItemDefinition[] items = new ItemDefinition[8000];
		for (int id = 0; id < items.length; id++) {
			items[id] = new ItemDefinition(id);
		}
		ItemDefinition.init(items);
		SavedAttributes.register(NUMBER);
		SavedAttributes.register(FLAG);
		SavedAttributes.register(TEXT);
	}

	/**
	 * Forgets the items.
	 */
	@AfterEach
	public void tearDown() {
		ItemDefinition.init(new ItemDefinition[0]);
	}

	/**
	 * Tests the first format, before attributes were saved.
	 * @throws Exception if the file cannot be read.
	 */
	@Test
	public void testFirstFormat() throws Exception {
		check(oldSave(false), false);
	}

	/**
	 * Tests the format with attributes, still with no number.
	 * @throws Exception if the file cannot be read.
	 */
	@Test
	public void testFormatWithAttributes() throws Exception {
		check(oldSave(true), true);
	}

	/**
	 * Reads an old file, saves it as a new one, and reads that: the player
	 * must be the same each time, and the new file must not hold their
	 * password.
	 * @param old The old file.
	 * @param attributes Whether it has attributes.
	 * @throws Exception if a file cannot be read.
	 */
	private void check(byte[] old, boolean attributes) throws Exception {
		Path file = saves.resolve("mod_ash.dat");
		Files.write(file, old);
		assertRefused("hunter3 x");
		assertRefused("");
		assertArrayEquals(old, Files.readAllBytes(file), "reading changes nothing");

		Player player = load("hUNTER2 X");
		checkPlayer(player, attributes);
		assertTrue(player.takeSaveRequest(), "converted at once, not minutes later");

		new BinaryPlayerSaver(saves).capture(player).write();
		String converted = Files.readString(file, StandardCharsets.ISO_8859_1);
		assertFalse(converted.toLowerCase().contains("hunter2"), "the password is in the file");

		assertRefused("hunter3 x");
		assertRefused("");
		Player again = load(PASSWORD);
		checkPlayer(again, attributes);
		assertFalse(again.takeSaveRequest(), "nothing left to convert");

		new BinaryPlayerSaver(saves).capture(again).write();
		assertEquals(converted, Files.readString(file, StandardCharsets.ISO_8859_1), "saved again, it is the same file");
	}

	/**
	 * Checks that a player is the one {@link #oldSave} wrote.
	 * @param player The player.
	 * @param attributes Whether they have attributes.
	 */
	private static void checkPlayer(Player player, boolean attributes) {
		assertEquals("Mod Ash", player.getName());
		assertNull(player.getCredentials().getPassword(), "what they typed is not kept");
		assertEquals(PrivilegeLevel.MODERATOR, player.getPrivilegeLevel());
		assertTrue(player.isMembers());
		assertEquals(new Position(3087, 3496, 2), player.getPosition());
		assertTrue(player.hasDesignedCharacter());
		assertEquals(Gender.FEMALE, player.getAppearance().getGender());
		assertArrayEquals(new int[] { 45, 255, 56, 61, 67, 70, 79 }, player.getAppearance().getStyle());
		assertArrayEquals(new int[] { 1, 2, 3, 4, 5 }, player.getAppearance().getColors());

		assertItem(player.getInventory(), 0, 995, Integer.MAX_VALUE);
		assertItem(player.getInventory(), 27, 0, 1);
		assertEquals(2, player.getInventory().size());
		assertItem(player.getEquipment(), 3, 4151, 1);
		assertEquals(1, player.getEquipment().size());
		assertItem(player.getBank(), 351, 7999, 12);
		assertEquals(1, player.getBank().size());

		for (int id = 0; id < player.getSkillSet().size(); id++) {
			Skill skill = player.getSkillSet().getSkill(id);
			assertEquals(100.5 * (id + 1), skill.getExperience());
			assertEquals(id, skill.getCurrentLevel());
			assertEquals(SkillSet.getLevelForExperience(100.5 * (id + 1)), skill.getMaximumLevel());
		}

		assertEquals(attributes ? -5L : null, player.getAttribute(NUMBER));
		assertEquals(attributes ? true : null, player.getAttribute(FLAG));
		assertEquals(attributes ? "some text" : null, player.getAttribute(TEXT));
		assertEquals(attributes ? 77L : null, player.getAttribute(FORGOTTEN), "a plugin that is not loaded today may be tomorrow");
	}

	/**
	 * Writes a player's file as servers before 1.0.6 did.
	 * @param attributes Whether to add attributes, as from 1.0.4.
	 * @return The file.
	 * @throws IOException if an I/O error occurs.
	 */
	private static byte[] oldSave(boolean attributes) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		DataOutputStream out = new DataOutputStream(bytes);
		out.writeBytes("Mod Ash\0");
		out.writeBytes(PASSWORD + "\0");
		out.writeByte(1); // moderator
		out.writeByte(1); // member
		writeRest(out);
		if (attributes) {
			writeAttributes(out);
		}
		return bytes.toByteArray();
	}

	/**
	 * Writes what every format so far has between the rank and the attributes.
	 * @param out The file.
	 * @throws IOException if an I/O error occurs.
	 */
	private static void writeRest(DataOutputStream out) throws IOException {
		out.writeShort(3087);
		out.writeShort(3496);
		out.writeByte(2);
		out.writeByte(1); // has designed their character
		out.write(new byte[] { 1, 45, (byte) 255, 56, 61, 67, 70, 79 }); // female, and her style
		out.write(new byte[] { 1, 2, 3, 4, 5 }); // colours
		writeItems(out, 28, new int[][] { { 0, 995, Integer.MAX_VALUE }, { 27, 0, 1 } });
		writeItems(out, 14, new int[][] { { 3, 4151, 1 } });
		writeItems(out, 352, new int[][] { { 351, 7999, 12 } });
		out.writeByte(21);
		for (int skill = 0; skill < 21; skill++) {
			out.writeByte(skill); // the level it is at now
			out.writeDouble(100.5 * (skill + 1)); // experience
		}
	}

	/**
	 * Writes the attributes.
	 * @param out The file.
	 * @throws IOException if an I/O error occurs.
	 */
	private static void writeAttributes(DataOutputStream out) throws IOException {
		out.writeShort(4);
		out.writeBytes(FLAG + "\0");
		out.writeByte(1);
		out.writeByte(1);
		out.writeBytes(FORGOTTEN + "\0");
		out.writeByte(0);
		out.writeLong(77);
		out.writeBytes(NUMBER + "\0");
		out.writeByte(0);
		out.writeLong(-5);
		out.writeBytes(TEXT + "\0");
		out.writeByte(2);
		out.writeBytes("some text\0");
	}

	/**
	 * Writes an inventory.
	 * @param out The file.
	 * @param capacity How many slots it has.
	 * @param items The items: slots, ids and amounts.
	 * @throws IOException if an I/O error occurs.
	 */
	private static void writeItems(DataOutputStream out, int capacity, int[][] items) throws IOException {
		out.writeShort(capacity);
		for (int slot = 0; slot < capacity; slot++) {
			int[] item = { slot, -1, 0 };
			for (int[] candidate : items) {
				item = candidate[0] == slot ? candidate : item;
			}
			out.writeShort(item[1] + 1);
			out.writeInt(item[2]);
		}
	}

	/**
	 * Writes a player's file in format 1, that of 1.0.6.
	 * @param format The number to say it is in.
	 * @param hash The hash of the password.
	 * @return The file.
	 * @throws IOException if an I/O error occurs.
	 */
	private static byte[] save(int format, PasswordHash hash) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		DataOutputStream out = new DataOutputStream(bytes);
		out.write(new byte[] { (byte) 0xFF, 'A', 'P', 'O' });
		out.writeShort(format);
		out.writeBytes("Mod Ash\0");
		hash.write(out);
		out.writeByte(1);
		out.writeByte(1);
		writeRest(out);
		writeAttributes(out);
		return bytes.toByteArray();
	}

	/**
	 * Tests the format this server writes, byte by byte: a change to it needs
	 * a new number, and code to read this one.
	 * @throws Exception if the file cannot be read.
	 */
	@Test
	public void testFormatOne() throws Exception {
		byte[] save = save(1, PasswordHash.of(PASSWORD));
		Path file = saves.resolve("mod_ash.dat");
		Files.write(file, save);
		Player player = load(PASSWORD);
		checkPlayer(player, true);
		new BinaryPlayerSaver(saves).capture(player).write();
		assertArrayEquals(save, Files.readAllBytes(file));
	}

	/**
	 * Tests a file from a newer server: this one does not know what is in it,
	 * and would lose it by saving the player again.
	 * @throws IOException if an I/O error occurs.
	 */
	@Test
	public void testNewerFormat() throws IOException {
		byte[] save = save(2, PasswordHash.of(PASSWORD));
		Files.write(saves.resolve("mod_ash.dat"), save);
		IOException e = assertThrows(IOException.class, () -> load(PASSWORD));
		assertTrue(e.getMessage().contains("format 2"), e.getMessage());
		assertArrayEquals(save, Files.readAllBytes(saves.resolve("mod_ash.dat")));
	}

	/**
	 * Tests files that end early, wherever they do: nobody is let in with half
	 * of what they own, to have the other half saved over.
	 * @throws IOException if an I/O error occurs.
	 */
	@Test
	public void testDamagedFiles() throws IOException {
		byte[] save = save(1, weakHash());
		for (int length = 0; length < save.length; length++) {
			Files.write(saves.resolve("mod_ash.dat"), Arrays.copyOf(save, length));
			assertThrows(Exception.class, () -> {
				PlayerLoaderResponse response = new BinaryPlayerLoader(saves).loadPlayer(new PlayerCredentials("mod ash", PASSWORD, 0, 0));
				if (response.getPlayer() == null) {
					throw new IOException("refused");
				}
			}, length + " of " + save.length + " bytes");
		}
	}

	/**
	 * Tests that a hash made with fewer iterations than are made now is made
	 * again when its player logs in: only then is their password known.
	 * @throws Exception if the file cannot be read.
	 */
	@Test
	public void testOutdatedHash() throws Exception {
		Path file = saves.resolve("mod_ash.dat");
		byte[] save = save(1, weakHash());
		Files.write(file, save);
		assertRefused("hunter3 x");

		Player player = load(PASSWORD);
		assertTrue(player.takeSaveRequest());
		assertFalse(player.getPasswordHash().isOutdated());
		new BinaryPlayerSaver(saves).capture(player).write();
		assertFalse(load(PASSWORD).takeSaveRequest());
	}

	/**
	 * Gets a hash of the password made with a single iteration.
	 * @return The hash.
	 * @throws IOException if an I/O error occurs.
	 */
	private static PasswordHash weakHash() throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		DataOutputStream out = new DataOutputStream(bytes);
		out.writeInt(1);
		out.write(new byte[16]);
		out.write(HexFormat.of().parseHex("7acb207164093001d8ef0326aa48d30aeda87e72347e2489c7346ac39db31ede"));
		return PasswordHash.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
	}

	/**
	 * Tests a name nobody has used: they start at home, with a password that
	 * is hashed from the first.
	 * @throws Exception if an error occurs.
	 */
	@Test
	public void testNewPlayer() throws Exception {
		Player player = load(PASSWORD);
		assertEquals(GameConstants.HOME, player.getPosition());
		assertNull(player.getCredentials().getPassword());
		assertTrue(player.getPasswordHash().matches(PASSWORD));
		new BinaryPlayerSaver(saves).capture(player).write();
		assertRefused("password");
		assertEquals(GameConstants.HOME, load(PASSWORD).getPosition());
	}

	/**
	 * Tests that a player without a password is not saved: they could never
	 * log in again.
	 */
	@Test
	public void testNoHash() {
		Player player = new Player(new PlayerCredentials("Mod Ash", PASSWORD, 0, 0), GameConstants.HOME);
		assertThrows(IllegalStateException.class, () -> new BinaryPlayerSaver(saves).capture(player));
	}

	/**
	 * Loads the player.
	 * @param password The password to log in with.
	 * @return The player.
	 * @throws Exception if the file cannot be read.
	 */
	private Player load(String password) throws Exception {
		PlayerLoaderResponse response = new BinaryPlayerLoader(saves).loadPlayer(new PlayerCredentials("Mod Ash", password, 0, 0));
		assertEquals(LoginConstants.STATUS_OK, response.getStatus());
		return response.getPlayer();
	}

	/**
	 * Checks that a password does not let anyone in.
	 * @param password The password.
	 * @throws Exception if the file cannot be read.
	 */
	private void assertRefused(String password) throws Exception {
		assertEquals(LoginConstants.STATUS_INVALID_CREDENTIALS,
				new BinaryPlayerLoader(saves).loadPlayer(new PlayerCredentials("mod_ash", password, 0, 0)).getStatus());
	}

	/**
	 * Checks an item.
	 * @param inventory The inventory it is in.
	 * @param slot Its slot.
	 * @param id Its id.
	 * @param amount Its amount.
	 */
	private static void assertItem(Inventory inventory, int slot, int id, int amount) {
		Item item = inventory.get(slot);
		assertNotNull(item, "slot " + slot);
		assertEquals(id, item.getId());
		assertEquals(amount, item.getAmount());
	}

}
