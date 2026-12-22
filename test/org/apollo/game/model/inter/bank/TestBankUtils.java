package org.apollo.game.model.inter.bank;

import static org.junit.jupiter.api.Assertions.*;

import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.def.ItemDefinition;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests banking at the edge of what a stack can hold: nothing is made and
 * nothing is lost.
 */
public class TestBankUtils {

	/**
	 * Coins, which stack.
	 */
	private static final int COINS = 995;

	/**
	 * The player.
	 */
	private Player player;

	/**
	 * Loads item definitions (coins stack) and makes a player.
	 */
	@BeforeEach
	public void setUp() {
		ItemDefinition[] definitions = new ItemDefinition[1000];
		for (int id = 0; id < definitions.length; id++) {
			definitions[id] = new ItemDefinition(id);
		}
		definitions[COINS].setStackable(true);
		ItemDefinition.init(definitions);
		player = new Player(new PlayerCredentials("banker", "pw", 0, 0), new Position(3222, 3222));
	}

	/**
	 * Tests depositing more than the bank's stack can take: what it cannot
	 * take stays in the inventory. It was once lost.
	 */
	@Test
	public void testDepositOntoAFullStack() {
		player.getBank().set(0, new Item(COINS, Integer.MAX_VALUE - 100));
		player.getInventory().set(3, new Item(COINS, 1000));
		assertTrue(BankUtils.deposit(player, 3, COINS, 1000));
		assertEquals(Integer.MAX_VALUE, player.getBank().getAmount(COINS));
		assertEquals(900, player.getInventory().getAmount(COINS));
		assertEquals(Integer.MAX_VALUE + 900L, (long) player.getBank().getAmount(COINS)
				+ player.getInventory().getAmount(COINS), "every coin still there");
	}

	/**
	 * Tests withdrawing more than the inventory's stack can take: what it
	 * cannot take stays in the bank.
	 */
	@Test
	public void testWithdrawOntoAFullStack() {
		player.getBank().set(0, new Item(COINS, 1000));
		player.getInventory().set(0, new Item(COINS, Integer.MAX_VALUE - 100));
		assertTrue(BankUtils.withdraw(player, 0, COINS, 1000));
		assertEquals(Integer.MAX_VALUE, player.getInventory().getAmount(COINS));
		assertEquals(900, player.getBank().getAmount(COINS));
	}

	/**
	 * Tests depositing from an empty slot: nothing happens (it once threw).
	 */
	@Test
	public void testDepositFromAnEmptySlot() {
		assertFalse(BankUtils.deposit(player, 3, COINS, 1));
		assertEquals(0, player.getBank().getAmount(COINS));
	}

	/**
	 * Tests amounts no client's own interface can enter, but a forged packet
	 * can: a negative "Deposit X" once added to the stack it should have
	 * taken from.
	 */
	@Test
	public void testNegativeAmounts() {
		player.getInventory().set(0, new Item(COINS, 100));
		player.getBank().set(0, new Item(COINS, 100));
		for (int amount : new int[] { -1, -1000, Integer.MIN_VALUE }) {
			assertFalse(BankUtils.deposit(player, 0, COINS, amount));
			assertFalse(BankUtils.withdraw(player, 0, COINS, amount));
			assertEquals(100, player.getInventory().getAmount(COINS), "after " + amount);
			assertEquals(100, player.getBank().getAmount(COINS), "after " + amount);
		}
	}

	/**
	 * Tests depositing notes into a full bank that holds the item itself:
	 * they join it. The bank once looked for the note, which it never holds.
	 */
	@Test
	public void testDepositNotesIntoAFullBank() {
		int sword = 10, note = 11;
		ItemDefinition[] definitions = new ItemDefinition[1000];
		for (int id = 0; id < definitions.length; id++) {
			definitions[id] = new ItemDefinition(id);
		}
		definitions[note].setNoteInfoId(sword);
		definitions[note].setNoteGraphicId(799);
		ItemDefinition.init(definitions);
		for (int slot = 0; slot < player.getBank().capacity(); slot++) {
			player.getBank().set(slot, new Item(slot == 0 ? sword : 100 + slot, 1));
		}
		player.getInventory().set(0, new Item(note, 5));
		assertTrue(BankUtils.deposit(player, 0, note, 5));
		assertEquals(6, player.getBank().getAmount(sword));
		assertEquals(0, player.getInventory().getAmount(note));
	}

}
