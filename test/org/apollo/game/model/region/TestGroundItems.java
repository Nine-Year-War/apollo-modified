package org.apollo.game.model.region;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import org.apollo.game.event.Event;
import org.apollo.game.event.impl.ClearRegionEvent;
import org.apollo.game.event.impl.RegionUpdateEvent;
import org.apollo.game.event.impl.RegionUpdateEvent.AddGroundItem;
import org.apollo.game.event.impl.RegionUpdateEvent.Operation;
import org.apollo.game.event.impl.RegionUpdateEvent.RemoveGroundItem;
import org.apollo.game.event.impl.RegionUpdateEvent.UpdateGroundItem;
import org.apollo.game.model.Inventory;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.def.ItemDefinition;
import org.apollo.game.model.def.UntradeableItems;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests the ground items: their life (private, public, gone), piles,
 * taking them without ever making more than there were, dropping from the
 * inventory, the limits, world items, and exactly what each client is sent.
 */
public class TestGroundItems {

	/**
	 * Item ids: stackable coins and arrows, a sword that does not stack.
	 */
	private static final int COINS = 995, ARROW = 882, SWORD = 1277;

	/**
	 * Where the tests happen.
	 */
	private static final Position HERE = new Position(3222, 3222), EAST = new Position(3223, 3222);

	/**
	 * The current tick.
	 */
	private long tick = 1000;

	/**
	 * The map.
	 */
	private RegionRepository regions;

	/**
	 * The ground items being tested.
	 */
	private GroundItems ground;

	/**
	 * Two players: an owner and someone else.
	 */
	private Player alice, bob;

	/**
	 * Loads item definitions (coins and arrows stack), a map square round
	 * Lumbridge, and two players whose clients have loaded the map there.
	 */
	@BeforeEach
	public void setUp() {
		ItemDefinition[] definitions = new ItemDefinition[2000];
		for (int id = 0; id < definitions.length; id++) {
			definitions[id] = new ItemDefinition(id);
		}
		definitions[COINS].setStackable(true);
		definitions[ARROW].setStackable(true);
		ItemDefinition.init(definitions);

		regions = new RegionRepository();
		regions.createSquare(50, 50);
		ground = new GroundItems(regions, () -> tick);
		alice = player("alice");
		bob = player("bob");
	}

	/**
	 * Makes a player whose client has loaded the map round HERE and has been
	 * sent its ground items.
	 * @param name The name.
	 * @return The player.
	 */
	private static Player player(String name) {
		Player player = new Player(new PlayerCredentials(name, "pw", 0, 0), HERE);
		player.setLastKnownRegion(HERE);
		player.setGroundItemPlane(0);
		return player;
	}

	/**
	 * Tests that an item that cannot be traded is never anyone else's, however
	 * it came to be on the ground and whatever joins its pile, and disappears
	 * when any other would.
	 * @throws IOException if the list cannot be read.
	 */
	@Test
	public void testUntradeableItemsStayTheirOwners() throws IOException {
		assertEquals(2, UntradeableItems.load(new StringReader("# comment\n\n" + SWORD + "\tSword\n" + ARROW + "\n")));
		try {
			GroundItem sword = ground.drop(alice, SWORD, 1, HERE);
			alice.getInventory().set(0, new Item(ARROW, 5));
			assertTrue(ground.dropFromInventory(alice, 0, ARROW));
			GroundItem coins = ground.drop(alice, COINS, 5, HERE);
			advance(50);
			assertNotNull(ground.drop(alice, ARROW, 5, HERE));
			advance(GroundItems.REVEAL_TICKS + 1);

			assertTrue(coins.isPublic());
			assertFalse(sword.isPublic());
			assertNull(ground.find(bob, SWORD, HERE));
			assertNull(ground.find(bob, ARROW, HERE));
			assertEquals(0, ground.take(bob, sword));
			assertEquals(10, ground.find(alice, ARROW, HERE).getAmount());
			assertEquals(List.of(new AddGroundItem(COINS, 5, 3222, 3222)), adds(bob));

			advance(GroundItems.DESPAWN_TICKS - GroundItems.REVEAL_TICKS - 51);
			assertFalse(sword.isOnGround(), "3 minutes after it was dropped");
			advance(50);
			assertEquals(0, ground.size());
		} finally {
			UntradeableItems.clear();
		}
		assertThrows(IOException.class, () -> UntradeableItems.load(new StringReader("Sword\t1277\n")));
		assertThrows(IOException.class, () -> UntradeableItems.load(new StringReader("-1\tSword\n")));
	}

	/**
	 * Gets every item a player who has just arrived is shown.
	 * @param player The player.
	 * @return The items.
	 */
	private List<Operation> adds(Player player) {
		player.setGroundItemPlane(1); // as if they had been upstairs
		return sent(player);
	}

	/**
	 * Advances the clock and fires the timers, as the world does each tick.
	 * @param ticks How many ticks.
	 */
	private void advance(int ticks) {
		for (int i = 0; i < ticks; i++) {
			ground.endTick();
			tick++;
			ground.pulse();
		}
	}

	/**
	 * Gets the operations a player is sent this tick, from region updates.
	 * @param player The player.
	 * @return The operations, in order.
	 */
	private List<Operation> sent(Player player) {
		List<Operation> operations = new ArrayList<>();
		for (Event event : ground.events(player)) {
			if (event instanceof RegionUpdateEvent update) {
				operations.addAll(update.getOperations());
			}
		}
		return operations;
	}

	/**
	 * Gets how many of an item a player carries.
	 * @param player The player.
	 * @param id The item.
	 * @return The amount.
	 */
	private static int carried(Player player, int id) {
		return player.getInventory().getAmount(id);
	}

	// --- life -----------------------------------------------------------------

	/**
	 * Tests a dropped item's life: its owner's alone for 100 ticks, then
	 * everyone's, gone 300 ticks after the drop; and who is told what.
	 */
	@Test
	public void testPrivateThenPublicThenGone() {
		GroundItem item = ground.drop(alice, SWORD, 1, HERE);
		assertNotNull(item);
		assertFalse(item.isPublic());
		assertEquals(List.of(new AddGroundItem(SWORD, 1, 3222, 3222)), sent(alice));
		assertEquals(List.of(), sent(bob), "only the owner sees it");
		assertNull(ground.find(bob, SWORD, HERE));

		advance(GroundItems.REVEAL_TICKS - 1);
		assertFalse(item.isPublic());
		advance(1);
		assertTrue(item.isPublic());
		assertEquals(List.of(new AddGroundItem(SWORD, 1, 3222, 3222)), sent(bob), "everyone else now sees it");
		assertEquals(List.of(), sent(alice), "its owner had it already");
		assertSame(item, ground.find(bob, SWORD, HERE));

		advance(GroundItems.DESPAWN_TICKS - GroundItems.REVEAL_TICKS - 1);
		assertTrue(item.isOnGround());
		advance(1);
		assertFalse(item.isOnGround());
		assertEquals(0, ground.size());
		assertEquals(List.of(new RemoveGroundItem(SWORD, 3222, 3222)), sent(alice));
		assertEquals(List.of(new RemoveGroundItem(SWORD, 3222, 3222)), sent(bob));
		assertTrue(regions.get(HERE).getGroundItems().isEmpty());
	}

	/**
	 * Tests piles: a stackable item joins its owner's private pile on the
	 * tile and starts its timers again; not another player's, not a public
	 * one, not past the most an amount can be; an item that does not stack
	 * never does.
	 */
	@Test
	public void testPiles() {
		GroundItem pile = ground.drop(alice, COINS, 10, HERE);
		ground.endTick();
		advance(50);
		assertSame(pile, ground.drop(alice, COINS, 5, HERE));
		assertEquals(15, pile.getAmount());
		assertEquals(List.of(new UpdateGroundItem(COINS, 3222, 3222, 10, 15)), sent(alice));
		advance(GroundItems.REVEAL_TICKS - 1);
		assertFalse(pile.isPublic(), "the pile's timers started again");
		advance(1);
		assertTrue(pile.isPublic());

		assertNotSame(pile, ground.drop(alice, COINS, 5, HERE), "a public pile is not joined");
		assertNotSame(pile, ground.drop(bob, COINS, 5, HERE), "nor someone else's");
		assertNotSame(ground.drop(alice, SWORD, 1, HERE), ground.drop(alice, SWORD, 1, HERE), "swords do not stack");

		GroundItem full = ground.drop(alice, ARROW, Integer.MAX_VALUE - 2, EAST);
		assertNotSame(full, ground.drop(alice, ARROW, 5, EAST), "no pile past the most an amount can be");
		assertEquals(Integer.MAX_VALUE - 2, full.getAmount());
		assertThrows(IllegalArgumentException.class, () -> ground.drop(alice, SWORD, 2, HERE));
		assertThrows(IllegalArgumentException.class, () -> ground.drop(alice, COINS, 0, HERE));
	}

	// --- taking -----------------------------------------------------------------

	/**
	 * Tests taking: into the inventory, then gone from the ground and from
	 * clients; never twice; never someone else's private item.
	 */
	@Test
	public void testTake() {
		GroundItem coins = ground.drop(alice, COINS, 100, HERE);
		assertEquals(0, ground.take(bob, coins), "not his to see");
		assertEquals(0, carried(bob, COINS));
		ground.endTick();

		assertEquals(100, ground.take(alice, coins));
		assertEquals(100, carried(alice, COINS));
		assertFalse(coins.isOnGround());
		assertEquals(List.of(new RemoveGroundItem(COINS, 3222, 3222)), sent(alice));
		assertEquals(0, ground.take(alice, coins), "gone: nothing more to take");
		assertEquals(100, carried(alice, COINS));
		assertNull(ground.find(alice, COINS, HERE));
		assertEquals(0, ground.size());
	}

	/**
	 * Tests taking with too little room: nothing when the inventory is full,
	 * and the rest left on the ground when a stack can only take part.
	 */
	@Test
	public void testTakeWithoutRoom() {
		Inventory inventory = alice.getInventory();
		for (int slot = 0; slot < inventory.capacity(); slot++) {
			inventory.set(slot, new Item(SWORD, 1));
		}
		GroundItem sword = ground.drop(alice, SWORD, 1, HERE);
		assertEquals(0, ground.take(alice, sword));
		assertTrue(sword.isOnGround(), "still there");

		inventory.set(0, new Item(COINS, Integer.MAX_VALUE - 10));
		GroundItem coins = ground.drop(alice, COINS, 50, HERE);
		ground.endTick();
		assertEquals(10, ground.take(alice, coins));
		assertEquals(Integer.MAX_VALUE, carried(alice, COINS));
		assertTrue(coins.isOnGround());
		assertEquals(40, coins.getAmount(), "the rest stays");
		assertEquals(List.of(new UpdateGroundItem(COINS, 3222, 3222, 50, 40)), sent(alice));
	}

	/**
	 * Tests which pile a player means: their own first, otherwise the oldest
	 * they can see.
	 */
	@Test
	public void testFind() {
		GroundItem bobs = ground.drop(bob, SWORD, 1, HERE);
		advance(GroundItems.REVEAL_TICKS);
		GroundItem alices = ground.drop(alice, SWORD, 1, HERE);
		assertSame(alices, ground.find(alice, SWORD, HERE));
		assertSame(bobs, ground.find(bob, SWORD, HERE));
		assertNull(ground.find(alice, SWORD, EAST));
	}

	// --- dropping from the inventory ------------------------------------------

	/**
	 * Tests dropping from the inventory: the whole stack lands where the
	 * player stands; a slot that does not hold what the client says drops
	 * nothing.
	 */
	@Test
	public void testDropFromInventory() {
		Inventory inventory = alice.getInventory();
		inventory.set(4, new Item(COINS, 500));
		assertFalse(ground.dropFromInventory(alice, 4, SWORD), "not what the slot holds");
		assertFalse(ground.dropFromInventory(alice, 5, COINS), "an empty slot");
		assertFalse(ground.dropFromInventory(alice, 28, COINS), "no such slot");
		assertFalse(ground.dropFromInventory(alice, -1, COINS));
		assertEquals(500, carried(alice, COINS));
		assertEquals(0, ground.size());

		assertTrue(ground.dropFromInventory(alice, 4, COINS));
		assertNull(inventory.get(4));
		GroundItem coins = ground.find(alice, COINS, HERE);
		assertEquals(500, coins.getAmount());
		assertEquals(alice.getEncodedName(), coins.getOwner());

		inventory.set(4, new Item(COINS, 0));
		assertFalse(ground.dropFromInventory(alice, 4, COINS), "nothing to drop");
	}

	/**
	 * Tests the limits: a full tile takes nothing more, and an item dropped
	 * from the inventory where there is no room stays in it.
	 */
	@Test
	public void testLimits() {
		for (int i = 0; i < GroundItems.MAX_PER_TILE; i++) {
			assertNotNull(ground.drop(bob, SWORD, 1, HERE));
		}
		assertNull(ground.drop(bob, SWORD, 1, HERE));
		assertNotNull(ground.drop(bob, SWORD, 1, EAST), "the next tile has room");

		alice.getInventory().set(0, new Item(SWORD, 1));
		assertFalse(ground.dropFromInventory(alice, 0, SWORD));
		assertEquals(1, carried(alice, SWORD), "kept, not lost");
		assertEquals(GroundItems.MAX_PER_TILE + 1, ground.size());

		assertNull(ground.drop(alice, SWORD, 1, new Position(100, 100)), "no map there");
		alice.setPosition(new Position(100, 100));
		assertFalse(ground.dropFromInventory(alice, 0, SWORD));
		assertEquals(1, carried(alice, SWORD));
	}

	// --- world items ------------------------------------------------------------

	/**
	 * Tests a world item: everyone's at once, there until taken, and back
	 * after its respawn time.
	 */
	@Test
	public void testWorldItem() {
		GroundItem pot = ground.spawn(SWORD, 1, HERE, 50);
		assertTrue(pot.isPublic());
		assertEquals(List.of(new AddGroundItem(SWORD, 1, 3222, 3222)), sent(bob));
		advance(GroundItems.DESPAWN_TICKS * 2);
		assertTrue(pot.isOnGround(), "it stays");

		assertEquals(1, ground.take(bob, pot));
		assertNull(ground.find(alice, SWORD, HERE));
		advance(49);
		assertNull(ground.find(alice, SWORD, HERE));
		advance(1);
		GroundItem back = ground.find(alice, SWORD, HERE);
		assertNotNull(back, "back again");
		assertNotSame(pot, back);
		assertEquals(List.of(new AddGroundItem(SWORD, 1, 3222, 3222)), sent(alice));
	}

	// --- clients ----------------------------------------------------------------

	/**
	 * Tests what a client is sent when its map moves or its player changes
	 * plane: every region that has had items cleared, then what the player
	 * sees there; nothing to clear for a client that has had none since it
	 * logged in.
	 */
	@Test
	public void testEverythingSentAfresh() {
		ground.drop(alice, SWORD, 1, HERE);
		ground.drop(bob, COINS, 7, EAST);
		ground.drop(alice, ARROW, 3, new Position(3222, 3222, 1));
		ground.endTick();

		Player carol = player("carol");
		carol.setGroundItemPlane(Player.NO_GROUND_ITEM_PLANE);
		carol.setRegionChanged(true);
		assertEquals(List.of(), ground.events(carol), "nothing she can see, and nothing to clear");
		assertEquals(0, carol.getGroundItemPlane());

		alice.setRegionChanged(true);
		List<Event> events = ground.events(alice);
		assertEquals(2, events.size());
		ClearRegionEvent clear = (ClearRegionEvent) events.get(0);
		assertEquals(new Position(3216, 3216), clear.getRegion());
		assertEquals(List.of(new AddGroundItem(SWORD, 1, 3222, 3222)),
				((RegionUpdateEvent) events.get(1)).getOperations(), "hers, not bob's private coins");

		alice.setRegionChanged(false);
		alice.setPosition(new Position(3222, 3222, 1));
		events = ground.events(alice);
		assertEquals(2, events.size(), "a new plane: cleared and sent afresh");
		assertEquals(List.of(new AddGroundItem(ARROW, 3, 3222, 3222)), ((RegionUpdateEvent) events.get(1)).getOperations());
		assertEquals(1, alice.getGroundItemPlane());
		assertEquals(List.of(), ground.events(alice), "then only changes");
	}

	/**
	 * Tests that a client is only sent changes in its loaded map, on its
	 * plane.
	 */
	@Test
	public void testChangesInView() {
		regions.createSquare(51, 50);
		assertNotNull(ground.drop(alice, SWORD, 1, new Position(3222 + 60, 3222)), "past the loaded map's edge");
		ground.drop(alice, SWORD, 1, new Position(3222, 3222, 1));
		assertEquals(List.of(), sent(alice));
		ground.drop(alice, SWORD, 1, new Position(3222 + 40, 3222));
		assertEquals(List.of(new AddGroundItem(SWORD, 1, 3262, 3222)), sent(alice));
	}

	/**
	 * Tests that a pile going from a tile where the player sees other piles
	 * of the same item is sent as all of them taken off and the rest put
	 * back: the client takes off the first with the id, which may not be the
	 * one that went.
	 */
	@Test
	public void testRemovalAmongPilesOfTheSameItem() {
		GroundItem bobs = ground.drop(bob, COINS, 500, HERE);
		advance(GroundItems.REVEAL_TICKS);
		GroundItem alices = ground.drop(alice, COINS, 10, HERE);
		ground.endTick();

		assertEquals(10, ground.take(alice, alices));
		assertEquals(List.of(new RemoveGroundItem(COINS, 3222, 3222), new RemoveGroundItem(COINS, 3222, 3222),
				new AddGroundItem(COINS, 500, 3222, 3222)), sent(alice));
		assertEquals(List.of(), sent(bob), "he never saw hers");
		ground.endTick();

		assertEquals(500, ground.take(bob, bobs));
		assertEquals(List.of(new RemoveGroundItem(COINS, 3222, 3222)), sent(alice), "the last one: just taken off");
	}

	/**
	 * Tests that an item put down and taken in the same tick sends nothing.
	 */
	@Test
	public void testPutAndTakenInOneTick() {
		GroundItem sword = ground.drop(alice, SWORD, 1, HERE);
		assertEquals(1, ground.take(alice, sword));
		assertEquals(List.of(), sent(alice));
	}

	/**
	 * Tests that changes are only sent in the tick they happen.
	 */
	@Test
	public void testChangesForgotten() {
		ground.drop(alice, SWORD, 1, HERE);
		assertEquals(1, sent(alice).size());
		ground.endTick();
		assertEquals(List.of(), sent(alice));
	}

	/**
	 * Tests that a timer for an item already gone does nothing, and a pile
	 * that has joined another drop keeps only its newest timer.
	 */
	@Test
	public void testStaleTimers() {
		GroundItem sword = ground.drop(alice, SWORD, 1, HERE);
		ground.remove(sword);
		assertFalse(ground.remove(sword), "only once");
		advance(GroundItems.DESPAWN_TICKS);
		assertEquals(0, ground.size());

		GroundItem pile = ground.drop(alice, COINS, 1, HERE);
		advance(GroundItems.REVEAL_TICKS - 1);
		ground.drop(alice, COINS, 1, HERE);
		long joined = tick;
		advance(1);
		assertFalse(pile.isPublic(), "the old timer no longer counts");
		while (tick < joined + GroundItems.DESPAWN_TICKS - 1) {
			advance(1);
		}
		assertTrue(pile.isOnGround(), "its timers run from the join");
		advance(1);
		assertFalse(pile.isOnGround());
	}

}
