package org.apollo.game.action;

import static org.junit.jupiter.api.Assertions.*;

import org.apollo.game.event.handler.EventHandlerContext;
import org.apollo.game.event.handler.impl.DropItemEventHandler;
import org.apollo.game.event.handler.impl.PickupItemEventHandler;
import org.apollo.game.event.impl.ItemOptionEvent;
import org.apollo.game.event.impl.PickupItemEvent;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.game.model.def.ItemDefinition;
import org.apollo.game.model.inv.SynchronizationInventoryListener;
import org.apollo.game.model.region.GroundItem;
import org.apollo.game.model.region.GroundItems;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests dropping and taking items through the world, its scheduler and
 * walking queues: the drop option, and taking an item from the ground when
 * the player arrives, from a table, or not at all.
 */
public class TestPickupItemAction {

	/**
	 * Item ids: coins stack, a sword does not, and a "destroy" item names its
	 * own fifth option.
	 */
	private static final int COINS = 995, SWORD = 1277, DESTROY = 1278;

	/**
	 * Where the tests happen.
	 */
	private static final Position HERE = new Position(3222, 3222);

	/**
	 * The player.
	 */
	private Player player;

	/**
	 * The ground items.
	 */
	private GroundItems ground;

	/**
	 * Did the last handler break the chain?
	 */
	private boolean broken;

	/**
	 * A handler context that notes a break.
	 */
	private final EventHandlerContext context = new EventHandlerContext() {
		@Override
		public void breakHandlerChain() {
			broken = true;
		}
	};

	/**
	 * Loads definitions and an open map square, and puts a player at HERE.
	 */
	@BeforeEach
	public void setUp() {
		ItemDefinition[] definitions = new ItemDefinition[2000];
		for (int id = 0; id < definitions.length; id++) {
			definitions[id] = new ItemDefinition(id);
		}
		definitions[COINS].setStackable(true);
		definitions[DESTROY].setInventoryAction(4, "Destroy");
		ItemDefinition.init(definitions);
		World.getWorld().getRegionRepository().createSquare(50, 50);
		ground = World.getWorld().getGroundItems();
		ground.clear();
		player = new Player(new PlayerCredentials("picker", "pw", 0, 0), HERE);
	}

	/**
	 * Takes the map and its items out of the world again.
	 */
	@AfterEach
	public void tearDown() {
		player.stopAction();
		World.getWorld().getRegionRepository().clear();
		ground.clear();
	}

	/**
	 * Runs a tick: tasks, then the player's step.
	 */
	private void tick() {
		World.getWorld().pulse();
		player.getWalkingQueue().pulse();
	}

	/**
	 * Clicks "Take" on an item.
	 * @param id The item.
	 * @param position Its tile.
	 */
	private void take(int id, Position position) {
		broken = false;
		new PickupItemEventHandler().handle(context, player, new PickupItemEvent(id, position.getX(), position.getY()));
	}

	/**
	 * Tests taking an item from the tile the player stands on: at once.
	 */
	@Test
	public void testTakeUnderfoot() {
		ground.drop(player, COINS, 50, HERE);
		take(COINS, HERE);
		tick();
		assertEquals(50, player.getInventory().getAmount(COINS));
		assertEquals(0, ground.size());
	}

	/**
	 * Tests walking to an item: taken on the tick the player arrives.
	 */
	@Test
	public void testTakeOnArrival() {
		Position there = new Position(3225, 3222);
		ground.drop(player, SWORD, 1, there);
		player.getWalkingQueue().addStep(there);
		take(SWORD, there);
		tick();
		tick();
		assertEquals(0, player.getInventory().getAmount(SWORD));
		tick();
		assertEquals(there, player.getPosition());
		assertEquals(1, player.getInventory().getAmount(SWORD), "taken as the player arrives");
	}

	/**
	 * Tests stopping short: nothing taken.
	 */
	@Test
	public void testStoppedShort() {
		Position there = new Position(3225, 3222);
		GroundItem sword = ground.drop(player, SWORD, 1, there);
		player.getWalkingQueue().addStep(new Position(3223, 3222));
		take(SWORD, there);
		for (int i = 0; i < 4; i++) {
			tick();
		}
		assertTrue(sword.isOnGround());
		assertEquals(0, player.getInventory().getAmount(SWORD));
		assertNull(player.getAction(), "given up");
	}

	/**
	 * Tests an item on a table (a tile no one can stand on): taken from next
	 * to it, but not from a diagonal.
	 */
	@Test
	public void testTakeFromTable() {
		Position table = new Position(3223, 3222);
		World.getWorld().getCollisionMap().addObject(3223, 3222, 0, 1, 1, 0, true);
		ground.drop(player, SWORD, 1, table);
		player.setPosition(new Position(3224, 3223));
		take(SWORD, table);
		tick();
		assertEquals(0, player.getInventory().getAmount(SWORD), "not from a diagonal");

		player.setPosition(new Position(3224, 3222));
		take(SWORD, table);
		tick();
		assertEquals(1, player.getInventory().getAmount(SWORD));
	}

	/**
	 * Tests an item taken by someone else before the player gets there.
	 */
	@Test
	public void testTakenFirst() {
		Position there = new Position(3224, 3222);
		GroundItem coins = ground.drop(GroundItem.NO_OWNER, COINS, 5, there);
		player.getWalkingQueue().addStep(there);
		take(COINS, there);
		Player other = new Player(new PlayerCredentials("quicker", "pw", 0, 0), there);
		assertEquals(5, ground.take(other, coins));
		tick();
		tick();
		assertEquals(0, player.getInventory().getAmount(COINS), "nothing left to take");
		assertEquals(5, other.getInventory().getAmount(COINS));
	}

	/**
	 * Tests the take option on an item the player cannot see: nothing
	 * starts.
	 */
	@Test
	public void testTakeUnseen() {
		ground.drop(new Player(new PlayerCredentials("owner", "pw", 0, 0), HERE), SWORD, 1, HERE);
		take(SWORD, HERE);
		assertTrue(broken);
		assertNull(player.getAction());
	}

	/**
	 * Tests the drop option: the item lands where the player stands; an
	 * item whose fifth option is not "Drop" is left to plugins; another
	 * interface's option is not a drop.
	 */
	@Test
	public void testDropOption() {
		player.getInventory().set(2, new Item(SWORD, 1));
		player.getInventory().set(3, new Item(DESTROY, 1));
		DropItemEventHandler handler = new DropItemEventHandler();
		int inventory = SynchronizationInventoryListener.INVENTORY_ID;

		broken = false;
		handler.handle(context, player, new ItemOptionEvent(5, 5064, SWORD, 2));
		assertFalse(broken);
		assertEquals(1, player.getInventory().getAmount(SWORD), "the bank's inventory: not a drop");
		handler.handle(context, player, new ItemOptionEvent(4, inventory, SWORD, 2));
		assertEquals(1, player.getInventory().getAmount(SWORD), "another option");

		handler.handle(context, player, new ItemOptionEvent(5, inventory, SWORD, 2));
		assertTrue(broken);
		assertEquals(0, player.getInventory().getAmount(SWORD));
		assertNotNull(ground.find(player, SWORD, HERE));

		broken = false;
		handler.handle(context, player, new ItemOptionEvent(5, inventory, DESTROY, 3));
		assertFalse(broken, "left to plugins");
		assertEquals(1, player.getInventory().getAmount(DESTROY));

		handler.handle(context, player, new ItemOptionEvent(5, inventory, 99_999, 3));
		assertTrue(broken, "no such item");
		assertEquals(1, player.getInventory().getAmount(DESTROY));
	}

}
