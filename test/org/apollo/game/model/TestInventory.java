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

}
