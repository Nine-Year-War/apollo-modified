package org.apollo.game.model;

import static org.junit.jupiter.api.Assertions.*;

import org.apollo.game.event.handler.EventHandlerContext;
import org.apollo.game.event.handler.impl.RemoveEventHandler;
import org.apollo.game.event.impl.FirstItemActionEvent;
import org.apollo.game.model.def.ItemDefinition;
import org.apollo.game.model.inv.InventoryAdapter;
import org.apollo.game.model.inv.SynchronizationInventoryListener;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Tests adding items to an {@link Inventory}, and removing equipment, which
 * used to duplicate items.
 */
public class TestInventory {

	/**
	 * A non-stackable item.
	 */
	private static final int SWORD = 1;

	/**
	 * Loads a few item definitions: all non-stackable.
	 */
	@BeforeAll
	public static void loadDefinitions() {
		ItemDefinition[] definitions = new ItemDefinition[4];
		for (int id = 0; id < definitions.length; id++) {
			definitions[id] = new ItemDefinition(id);
		}
		ItemDefinition.init(definitions);
	}

	/**
	 * Counts the events an inventory fires.
	 */
	private static final class EventCounter extends InventoryAdapter {

		/**
		 * The number of item updates seen.
		 */
		int updates;

		/**
		 * The number of capacity exceeded events seen.
		 */
		int exceeded;

		@Override
		public void itemUpdated(Inventory inventory, int slot, Item item) {
			updates++;
		}

		@Override
		public void itemsUpdated(Inventory inventory) {
			updates++;
		}

		@Override
		public void capacityExceeded(Inventory inventory) {
			exceeded++;
		}

	}

	/**
	 * Tests that adding an item which fits returns null, as documented.
	 */
	@Test
	public void testAddReturnsNullWhenEverythingFits() {
		Inventory inventory = new Inventory(28);
		assertNull(inventory.add(new Item(SWORD, 1)));
		assertNull(inventory.add(new Item(SWORD, 3)));
		assertEquals(4, inventory.size());
	}

	/**
	 * Tests that adding returns what does not fit, and says so.
	 */
	@Test
	public void testAddReturnsWhatDoesNotFit() {
		Inventory inventory = new Inventory(2);
		EventCounter events = new EventCounter();
		inventory.addListener(events);

		Item remaining = inventory.add(new Item(SWORD, 3));
		assertNotNull(remaining);
		assertEquals(1, remaining.getAmount());
		assertEquals(2, inventory.size());
		assertEquals(1, events.exceeded);
	}

	/**
	 * Tests that adding does not switch events back on when the caller has
	 * paused them.
	 */
	@Test
	public void testAddKeepsTheCallersPausedEvents() {
		Inventory inventory = new Inventory(28);
		EventCounter events = new EventCounter();
		inventory.addListener(events);

		inventory.stopFiringEvents();
		inventory.add(new Item(SWORD, 1));
		inventory.set(5, new Item(SWORD, 1));
		assertEquals(0, events.updates, "no events whilst paused");

		inventory.startFiringEvents();
		inventory.set(6, new Item(SWORD, 1));
		assertEquals(1, events.updates);
	}

	/**
	 * Tests that removing a wielded item moves it, rather than copying it.
	 */
	@Test
	public void testRemovingEquipmentDoesNotDuplicate() {
		Player player = new Player(new PlayerCredentials("test", "test", 0, 0), new Position(3222, 3222));
		player.getEquipment().set(EquipmentConstants.WEAPON, new Item(SWORD, 1));

		EventHandlerContext context = new EventHandlerContext() {
			@Override
			public void breakHandlerChain() {
			}
		};
		new RemoveEventHandler().handle(context, player,
				new FirstItemActionEvent(SynchronizationInventoryListener.EQUIPMENT_ID, SWORD, EquipmentConstants.WEAPON));

		assertNull(player.getEquipment().get(EquipmentConstants.WEAPON), "the weapon slot is empty");
		assertEquals(1, player.getInventory().size(), "the sword is in the inventory, once");
		assertEquals(SWORD, player.getInventory().get(0).getId());
	}

	/**
	 * Tests that every change to the items counts as a modification, so that
	 * what is cached from them (equipment bonuses) is worked out again.
	 */
	@Test
	public void testModificationCount() {
		Inventory inventory = new Inventory(4);
		int count = inventory.getModificationCount();
		inventory.set(0, new Item(1));
		assertTrue(inventory.getModificationCount() > count, "set");
		count = inventory.getModificationCount();
		inventory.add(2);
		assertTrue(inventory.getModificationCount() > count, "add");
		count = inventory.getModificationCount();
		inventory.swap(0, 1);
		assertTrue(inventory.getModificationCount() > count, "swap");
		count = inventory.getModificationCount();
		inventory.remove(2);
		assertTrue(inventory.getModificationCount() > count, "remove");
		count = inventory.getModificationCount();
		inventory.reset(0);
		assertTrue(inventory.getModificationCount() > count, "reset");
		count = inventory.getModificationCount();
		inventory.clear();
		assertTrue(inventory.getModificationCount() > count, "clear");
		count = inventory.getModificationCount();
		inventory.get(0);
		assertEquals(count, inventory.getModificationCount(), "reading is not a change");
	}

	/**
	 * Tests counting an item across slots and taking some of it, from a
	 * stack and from single items, without its definition (the item ids are
	 * past the definitions loaded).
	 */
	@Test
	public void testAmountAndTake() {
		Inventory inventory = new Inventory(28);
		inventory.set(3, new Item(554, 10)); // a stack
		inventory.set(5, new Item(4151, 1)); // single items
		inventory.set(9, new Item(4151, 1));
		assertEquals(10, inventory.getAmount(554));
		assertEquals(2, inventory.getAmount(4151));
		assertEquals(0, inventory.getAmount(995));

		assertEquals(7, inventory.take(554, 7));
		assertEquals(new Item(554, 3).getAmount(), inventory.get(3).getAmount());
		assertEquals(3, inventory.take(554, 5), "only what there is");
		assertNull(inventory.get(3), "a stack taken whole empties its slot");
		assertEquals(2, inventory.take(4151, 2));
		assertNull(inventory.get(5));
		assertNull(inventory.get(9));
		assertEquals(0, inventory.take(4151, 1));
		assertEquals(0, inventory.size());
	}

	/**
	 * Tests adding to a stack past the most an amount can be: the stack
	 * fills up and the rest comes back. The sum was once taken in ints, so it
	 * wrapped round to a negative stack, and the stack was then set to the
	 * excess rather than to the most.
	 */
	@Test
	public void testStackOverflow() {
		Inventory bank = new Inventory(10, Inventory.StackMode.STACK_ALWAYS);
		bank.set(0, new Item(SWORD, 2_000_000_000));
		Item rest = bank.add(new Item(SWORD, 500_000_000));
		assertEquals(Integer.MAX_VALUE, bank.get(0).getAmount());
		assertEquals(2_500_000_000L - Integer.MAX_VALUE, rest.getAmount());
		assertEquals(Integer.MAX_VALUE, bank.getAmount(SWORD), "nothing made, nothing lost");

		Item more = bank.add(new Item(SWORD, 5));
		assertEquals(5, more.getAmount(), "a full stack takes nothing");
		assertEquals(Integer.MAX_VALUE, bank.get(0).getAmount());
		assertNull(bank.add(new Item(SWORD + 1, 7)), "another item has room");
	}

	/**
	 * Tests a change of several steps: made whole, with one event, or not at
	 * all, with none, whether a step cannot be done or throws.
	 */
	@Test
	public void testTransact() {
		Inventory inventory = new Inventory(3);
		inventory.set(0, new Item(1));
		inventory.set(1, new Item(2, 5));
		EventCounter counter = new EventCounter();
		inventory.addListener(counter);
		int changes = inventory.getModificationCount();

		assertFalse(inventory.transact(() -> {
			inventory.reset(0);
			inventory.set(1, new Item(2, 4));
			inventory.set(2, new Item(3));
			return false;
		}));
		assertThrows(IllegalStateException.class, () -> inventory.transact(() -> {
			inventory.clear();
			throw new IllegalStateException();
		}));
		assertEquals(1, inventory.get(0).getId());
		assertEquals(5, inventory.get(1).getAmount());
		assertNull(inventory.get(2));
		assertEquals(2, inventory.size());
		assertEquals(0, counter.updates);
		assertNotEquals(changes, inventory.getModificationCount(), "what was cached meanwhile is out of date");

		assertTrue(inventory.transact(() -> {
			inventory.reset(0);
			inventory.set(2, new Item(3));
			return true;
		}));
		assertNull(inventory.get(0));
		assertEquals(3, inventory.get(2).getId());
		assertEquals(2, inventory.size());
		assertEquals(1, counter.updates, "one event for the whole change");
		inventory.reset(2);
		assertEquals(2, counter.updates, "events go on afterwards");
	}

	/**
	 * Tests a listener that fails, however badly: the change is made, the
	 * other listeners hear of it, and whoever made it carries on. Otherwise
	 * the rest of a change of several steps is lost, and the items with it.
	 */
	@Test
	public void testFailingListener() {
		Inventory inventory = new Inventory(1);
		inventory.addListener(new InventoryAdapter() {

			@Override
			public void itemUpdated(Inventory inventory, int slot, Item item) {
				throw new NoSuchMethodError("for this test");
			}

			@Override
			public void itemsUpdated(Inventory inventory) {
				throw new IllegalStateException("for this test");
			}

			@Override
			public void capacityExceeded(Inventory inventory) {
				throw new NoSuchMethodError("for this test");
			}

		});
		EventCounter counter = new EventCounter();
		inventory.addListener(counter);
		inventory.set(0, new Item(1));
		assertEquals(1, inventory.reset(0).getId());
		assertEquals(2, counter.updates);
		inventory.forceRefresh();
		assertEquals(3, counter.updates);
		inventory.forceCapacityExceeded();
		assertEquals(1, counter.exceeded);
	}

}
