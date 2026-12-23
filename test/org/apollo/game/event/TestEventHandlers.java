package org.apollo.game.event;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.apollo.SentEvents;
import org.apollo.game.action.DistancedAction;
import org.apollo.game.event.handler.EventHandler;
import org.apollo.game.event.handler.EventHandlerContext;
import org.apollo.game.event.handler.chain.EventHandlerChainGroup;
import org.apollo.game.event.impl.CharacterDesignEvent;
import org.apollo.game.event.impl.CommandEvent;
import org.apollo.game.event.impl.EnteredAmountEvent;
import org.apollo.game.event.impl.EquipEvent;
import org.apollo.game.event.impl.FifthItemActionEvent;
import org.apollo.game.event.impl.FirstItemActionEvent;
import org.apollo.game.event.impl.FourthItemActionEvent;
import org.apollo.game.event.impl.ItemActionEvent;
import org.apollo.game.event.impl.ObjectActionEvent;
import org.apollo.game.event.impl.OpenInterfaceSidebarEvent;
import org.apollo.game.event.impl.SecondItemActionEvent;
import org.apollo.game.event.impl.SecondObjectActionEvent;
import org.apollo.game.event.impl.SwitchItemEvent;
import org.apollo.game.event.impl.ThirdItemActionEvent;
import org.apollo.game.event.impl.UpdateItemsEvent;
import org.apollo.game.event.impl.UpdateSlottedItemsEvent;
import org.apollo.game.model.Appearance;
import org.apollo.game.model.EquipmentConstants;
import org.apollo.game.model.Gender;
import org.apollo.game.model.Inventory;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.game.model.def.EquipmentDefinition;
import org.apollo.game.model.def.ItemDefinition;
import org.apollo.game.model.def.StaticObjectDefinition;
import org.apollo.game.model.inter.bank.BankConstants;
import org.apollo.game.model.inter.bank.BankUtils;
import org.apollo.game.model.inv.SynchronizationInventoryListener;
import org.apollo.game.model.obj.ObjectType;
import org.apollo.game.model.obj.StaticObject;
import org.apollo.game.model.region.MapLoader;
import org.apollo.game.model.region.RegionRepository;
import org.apollo.io.EventHandlerChainParser;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Sends events through the real handler chains, those of
 * {@code data/events.xml}, as a client that has been tampered with would:
 * whatever it claims, the server only does what a real one could ask for.
 */
public final class TestEventHandlers {

	/**
	 * Item ids: a coin, a bow, a shield, arrows and a sword.
	 */
	private static final int COINS = 1, BOW = 2, SHIELD = 3, ARROWS = 4, SWORD = 5;

	/**
	 * A bank booth's id.
	 */
	private static final int BOOTH = 1;

	/**
	 * Where the booth stands.
	 */
	private static final Position BOOTH_TILE = new Position(3222, 3225);

	/**
	 * The event chains.
	 */
	private EventHandlerChainGroup chains;

	/**
	 * The player.
	 */
	private Player player;

	/**
	 * Defines the items, reads the chains and makes a player.
	 * @throws Exception if the chains cannot be read.
	 */
	@BeforeEach
	public void start() throws Exception {
		ItemDefinition[] items = new ItemDefinition[6];
		EquipmentDefinition[] equipment = new EquipmentDefinition[items.length];
		for (int id = 0; id < items.length; id++) {
			items[id] = new ItemDefinition(id);
		}
		items[COINS].setStackable(true);
		items[ARROWS].setStackable(true);
		equip(equipment, BOW, EquipmentConstants.WEAPON, true);
		equip(equipment, SHIELD, EquipmentConstants.SHIELD, false);
		equip(equipment, ARROWS, EquipmentConstants.ARROWS, false);
		equip(equipment, SWORD, EquipmentConstants.WEAPON, false);
		equipment[SWORD].setLevels(40, 1, 1, 1, 1);
		ItemDefinition.init(items);
		EquipmentDefinition.init(equipment);

		try (InputStream is = Files.newInputStream(Path.of("data", "events.xml"))) {
			chains = new EventHandlerChainParser(is).parse();
		}
		player = new Player(new PlayerCredentials("tester", "password", 0, 0), new Position(3222, 3222));
	}

	/**
	 * Clears what the tests loaded.
	 */
	@AfterEach
	public void stop() {
		World.getWorld().getRegionRepository().clear();
		ItemDefinition.init(new ItemDefinition[0]);
		EquipmentDefinition.init(new EquipmentDefinition[0]);
		StaticObjectDefinition.init(new StaticObjectDefinition[0]);
	}

	/**
	 * Defines an item that can be worn.
	 * @param definitions The definitions to add it to.
	 * @param id The item's id.
	 * @param slot The equipment slot.
	 * @param twoHanded Whether it takes both hands.
	 */
	private static void equip(EquipmentDefinition[] definitions, int id, int slot, boolean twoHanded) {
		definitions[id] = new EquipmentDefinition(id);
		definitions[id].setSlot(slot);
		definitions[id].setLevels(1, 1, 1, 1, 1);
		definitions[id].setFlags(twoHanded, false, false, false);
	}

	/**
	 * Clicks Wear or Wield on an item in the inventory.
	 * @param id The item the client says it is.
	 * @param slot The slot.
	 */
	private void wear(int id, int slot) {
		chains.getChain(EquipEvent.class).handle(player, new EquipEvent(SynchronizationInventoryListener.INVENTORY_ID, id, slot));
	}

	/**
	 * Clicks Remove on something worn.
	 * @param id The item the client says it is.
	 * @param slot The slot.
	 */
	private void remove(int id, int slot) {
		chains.getChain(ItemActionEvent.class).handle(player,
				new FirstItemActionEvent(SynchronizationInventoryListener.EQUIPMENT_ID, id, slot));
	}

	/**
	 * Drags an item.
	 * @param inventory The interface.
	 * @param from The slot it is in.
	 * @param to The slot it is dropped on.
	 */
	private void drag(int inventory, int from, int to) {
		chains.getChain(SwitchItemEvent.class).handle(player, new SwitchItemEvent(inventory, false, from, to));
	}

	/**
	 * Fills the inventory's empty slots with swords.
	 */
	private void fill() {
		while (player.getInventory().freeSlots() > 0) {
			player.getInventory().add(new Item(SWORD));
		}
	}

	/**
	 * Tests dragging: worn items stay in their slots, and the bank only moves
	 * whilst it is open.
	 */
	@Test
	public void testDragging() {
		player.getInventory().set(0, new Item(SHIELD));
		drag(SynchronizationInventoryListener.INVENTORY_ID, 0, 27);
		assertEquals(SHIELD, player.getInventory().get(27).getId());
		drag(SynchronizationInventoryListener.INVENTORY_ID, 27, 28);
		drag(SynchronizationInventoryListener.INVENTORY_ID, -1, 27);
		assertEquals(SHIELD, player.getInventory().get(27).getId(), "slots that do not exist");

		player.getEquipment().set(EquipmentConstants.SHIELD, new Item(SHIELD));
		drag(SynchronizationInventoryListener.EQUIPMENT_ID, EquipmentConstants.SHIELD, EquipmentConstants.HAT);
		assertNull(player.getEquipment().get(EquipmentConstants.HAT), "a shield is no hat");

		player.getBank().set(0, new Item(COINS, 5));
		drag(BankConstants.BANK_INVENTORY_ID, 0, 9);
		assertNull(player.getBank().get(9), "the bank is shut");
		player.getInterfaceSet().openWindow(BankConstants.BANK_WINDOW_ID);
		drag(BankConstants.BANK_INVENTORY_ID, 0, 9);
		assertEquals(5, player.getBank().get(9).getAmount());
	}

	/**
	 * Tests wearing something the client is wrong about, or that the player
	 * has not the level for.
	 */
	@Test
	public void testWearingNeedsTheItemAndTheLevel() {
		player.getInventory().set(0, new Item(SWORD));
		wear(BOW, 0);
		wear(SWORD, 1);
		wear(SWORD, 28);
		wear(SWORD, -1);
		wear(SWORD, 0);
		assertNull(player.getEquipment().get(EquipmentConstants.WEAPON), "Attack is 1, not 40");
		assertEquals(SWORD, player.getInventory().get(0).getId());

		player.getInventory().set(1, new Item(COINS, 3));
		wear(COINS, 1);
		assertEquals(3, player.getInventory().getAmount(COINS), "coins cannot be worn");
	}

	/**
	 * Tests that a bow takes the shield off and a shield the bow, and that
	 * neither is lost when there is no room.
	 */
	@Test
	public void testTwoHanded() {
		player.getInventory().set(0, new Item(BOW));
		player.getEquipment().set(EquipmentConstants.SHIELD, new Item(SHIELD));
		player.getEquipment().set(EquipmentConstants.WEAPON, new Item(SWORD));
		wear(BOW, 0);
		assertEquals(BOW, player.getEquipment().get(EquipmentConstants.WEAPON).getId());
		assertNull(player.getEquipment().get(EquipmentConstants.SHIELD));
		assertEquals(1, player.getInventory().getAmount(SHIELD));
		assertEquals(1, player.getInventory().getAmount(SWORD));

		int slot = player.getInventory().get(0).getId() == SHIELD ? 0 : 1;
		fill();
		wear(SHIELD, slot);
		assertEquals(BOW, player.getEquipment().get(EquipmentConstants.WEAPON).getId(), "no room for the bow");
		assertEquals(SHIELD, player.getInventory().get(slot).getId());
	}

	/**
	 * Tests that stacks which would pass the largest amount stay where they
	 * are, whole.
	 */
	@Test
	public void testStacksDoNotOverflow() {
		Inventory inventory = player.getInventory();
		Inventory equipment = player.getEquipment();
		int most = Integer.MAX_VALUE;

		inventory.set(0, new Item(ARROWS, most - 10));
		equipment.set(EquipmentConstants.ARROWS, new Item(ARROWS, 25));
		wear(ARROWS, 0);
		assertEquals(most + 15L, (long) inventory.getAmount(ARROWS) + equipment.get(EquipmentConstants.ARROWS).getAmount());

		inventory.set(0, new Item(ARROWS, most - 10));
		equipment.set(EquipmentConstants.ARROWS, new Item(ARROWS, 25));
		remove(ARROWS, EquipmentConstants.ARROWS);
		assertEquals(most, inventory.getAmount(ARROWS));
		assertEquals(15, equipment.get(EquipmentConstants.ARROWS).getAmount(), "what did not fit is still worn");
	}

	/**
	 * Tests taking something off with a full inventory, and something that is
	 * not worn.
	 */
	@Test
	public void testRemove() {
		player.getEquipment().set(EquipmentConstants.SHIELD, new Item(SHIELD));
		remove(BOW, EquipmentConstants.SHIELD);
		remove(SHIELD, EquipmentConstants.HAT);
		remove(SHIELD, 14);
		remove(SHIELD, -1);
		assertEquals(28, player.getInventory().freeSlots());

		fill();
		remove(SHIELD, EquipmentConstants.SHIELD);
		assertEquals(SHIELD, player.getEquipment().get(EquipmentConstants.SHIELD).getId());

		player.getInventory().reset(4);
		remove(SHIELD, EquipmentConstants.SHIELD);
		assertNull(player.getEquipment().get(EquipmentConstants.SHIELD));
		assertEquals(SHIELD, player.getInventory().get(4).getId());
	}

	/**
	 * Tests that handlers after the first, which is where plugins are, only
	 * hear of objects that are where the client says, on the player's plane.
	 */
	@Test
	public void testObjectsMustExist() {
		StaticObjectDefinition[] objects = { new StaticObjectDefinition(0), new StaticObjectDefinition(BOOTH) };
		StaticObjectDefinition.init(objects);
		RegionRepository regions = World.getWorld().getRegionRepository();
		regions.createSquare(50, 50);
		new MapLoader(null, regions, World.getWorld().getCollisionMap()).loadObject(new long[64],
				new StaticObject(BOOTH, BOOTH_TILE, ObjectType.INTERACTABLE, 0));

		List<ObjectActionEvent> heard = new ArrayList<>();
		chains.getChain(ObjectActionEvent.class).addLast(new EventHandler<>() {

			@Override
			public void handle(EventHandlerContext ctx, Player player, ObjectActionEvent event) {
				heard.add(event);
			}

		});

		click(0, BOOTH_TILE);
		click(BOOTH, new Position(3222, 3224));
		click(BOOTH, new Position(0, 0));
		click(65535, BOOTH_TILE);
		player.setPosition(new Position(3222, 3222, 1));
		click(BOOTH, BOOTH_TILE);
		assertEquals(List.of(), heard);

		player.setPosition(new Position(3222, 3222));
		click(BOOTH, BOOTH_TILE);
		assertEquals(1, heard.size());
	}

	/**
	 * Clicks an object's second option.
	 * @param id The object's id.
	 * @param position Its tile.
	 */
	private void click(int id, Position position) {
		chains.getChain(ObjectActionEvent.class).handle(player, new SecondObjectActionEvent(id, position));
	}

	/**
	 * Tests that an action waiting for the player to get somewhere gives up
	 * once they have stopped short of it, and not whilst they are walking.
	 */
	@Test
	public void testDistancedActionGivesUp() {
		List<String> done = new ArrayList<>();
		class Arrive extends DistancedAction<Player> {

			private Arrive(Position position) {
				super(0, true, player, position, 1);
			}

			@Override
			public void executeAction() {
				done.add("arrived");
				stop();
			}

		}

		World.getWorld().getRegionRepository().createSquare(50, 50);
		Arrive near = new Arrive(BOOTH_TILE);
		player.startAction(near);
		player.getWalkingQueue().addFirstStep(new Position(3222, 3224));
		near.execute();
		assertSame(near, player.getAction(), "on the way");
		player.setPosition(new Position(3222, 3224));
		player.getWalkingQueue().clear();
		near.execute();
		assertEquals(List.of("arrived"), done);
		assertNull(player.getAction());

		Arrive far = new Arrive(new Position(3240, 3240));
		player.startAction(far);
		far.execute();
		assertNull(player.getAction(), "standing still, out of reach");
		assertFalse(far.isRunning());
		assertEquals(1, done.size());
	}

	/**
	 * Tests the bank's clicks: Withdraw and Deposit 1, 5, 10, All and X, and
	 * that none of them work once it is shut.
	 */
	@Test
	public void testBankOptions() {
		player.getBank().set(0, new Item(COINS, 1000));
		withdraw(1);
		assertEquals(0, player.getInventory().getAmount(COINS), "the bank is shut");

		BankUtils.openBank(player);
		int expected = 0;
		for (int[] option : new int[][] { { 1, 1 }, { 2, 5 }, { 3, 10 } }) {
			withdraw(option[0]);
			expected += option[1];
			assertEquals(expected, player.getInventory().getAmount(COINS), "option " + option[0]);
		}
		withdraw(5);
		chains.getChain(EnteredAmountEvent.class).handle(player, new EnteredAmountEvent(84));
		assertEquals(100, player.getInventory().getAmount(COINS));
		chains.getChain(EnteredAmountEvent.class).handle(player, new EnteredAmountEvent(84));
		assertEquals(100, player.getInventory().getAmount(COINS), "an amount is for one question");

		chains.getChain(ItemActionEvent.class).handle(player, new FourthItemActionEvent(BankConstants.SIDEBAR_INVENTORY_ID, COINS, 0));
		assertEquals(0, player.getInventory().getAmount(COINS));
		assertEquals(1000, player.getBank().getAmount(COINS));

		withdraw(5);
		player.getInterfaceSet().close();
		chains.getChain(EnteredAmountEvent.class).handle(player, new EnteredAmountEvent(84));
		assertEquals(0, player.getInventory().getAmount(COINS), "it was shut before the answer");
	}

	/**
	 * Clicks an option of the first slot of the bank.
	 * @param option The option.
	 */
	private void withdraw(int option) {
		int bank = BankConstants.BANK_INVENTORY_ID;
		chains.getChain(ItemActionEvent.class).handle(player, switch (option) {
		case 1 -> new FirstItemActionEvent(bank, COINS, 0);
		case 2 -> new SecondItemActionEvent(bank, COINS, 0);
		case 3 -> new ThirdItemActionEvent(bank, COINS, 0);
		case 4 -> new FourthItemActionEvent(bank, COINS, 0);
		default -> new FifthItemActionEvent(bank, COINS, 0);
		});
	}

	/**
	 * Tests the deposit box's clicks: Deposit 1, 5, 10, All and X, dragging,
	 * and that none of them work once it is shut.
	 */
	@Test
	public void testDepositBox() {
		player.getInventory().set(0, new Item(COINS, 1000));
		deposit(1);
		assertEquals(1000, player.getInventory().get(0).getAmount(), "the box is shut");

		BankUtils.openDepositBox(player);
		assertTrue(player.getInterfaceSet().contains(BankConstants.DEPOSIT_BOX_WINDOW_ID));
		int expected = 0;
		for (int[] option : new int[][] { { 1, 1 }, { 2, 5 }, { 3, 10 } }) {
			deposit(option[0]);
			expected += option[1];
			assertEquals(expected, player.getBank().getAmount(COINS), "option " + option[0]);
		}
		deposit(5);
		chains.getChain(EnteredAmountEvent.class).handle(player, new EnteredAmountEvent(84));
		assertEquals(100, player.getBank().getAmount(COINS));
		drag(BankConstants.DEPOSIT_BOX_INVENTORY_ID, 0, 9);
		assertEquals(900, player.getInventory().get(9).getAmount());
		drag(BankConstants.DEPOSIT_BOX_INVENTORY_ID, 9, 0);

		deposit(5);
		player.getInterfaceSet().close();
		chains.getChain(EnteredAmountEvent.class).handle(player, new EnteredAmountEvent(84));
		deposit(4);
		assertEquals(100, player.getBank().getAmount(COINS), "it was shut before the answer");

		BankUtils.openDepositBox(player);
		deposit(4);
		assertEquals(1000, player.getBank().getAmount(COINS));
		assertEquals(0, player.getInventory().getAmount(COINS));
	}

	/**
	 * Tests that a deposit box only takes: nothing can be got out of the bank
	 * through one, whatever a forged packet asks for.
	 */
	@Test
	public void testNoWithdrawingFromADepositBox() {
		player.getBank().set(0, new Item(COINS, 1000));
		BankUtils.openDepositBox(player);
		for (int option = 1; option <= 5; option++) {
			withdraw(option);
			chains.getChain(EnteredAmountEvent.class).handle(player, new EnteredAmountEvent(84));
		}
		drag(BankConstants.BANK_INVENTORY_ID, 0, 9);
		assertEquals(0, player.getInventory().size());
		assertEquals(1000, player.getBank().get(0).getAmount());
	}

	/**
	 * Tests that the client is shown the inventory in the box for as long as
	 * it is open, and no longer: what listens to it must not pile up.
	 */
	@Test
	public void testDepositBoxShowsTheInventory() {
		for (int i = 0; i < 3; i++) {
			SentEvents.take(player);
			BankUtils.openDepositBox(player);
			player.getInventory().set(0, new Item(COINS, 5));
			assertEquals(List.of("all of it", "window", "slot 0"), shown());
			player.getInterfaceSet().close();
			SentEvents.take(player);
			player.getInventory().set(0, null);
			assertEquals(List.of(), shown());
		}
	}

	/**
	 * Takes what the client has been told about the deposit box.
	 * @return What it was told, in order.
	 */
	private List<String> shown() {
		List<String> shown = new ArrayList<>();
		for (Event event : SentEvents.take(player)) {
			if (event instanceof UpdateItemsEvent items && items.getInterfaceId() == BankConstants.DEPOSIT_BOX_INVENTORY_ID) {
				shown.add("all of it");
			} else if (event instanceof UpdateSlottedItemsEvent items && items.getInterfaceId() == BankConstants.DEPOSIT_BOX_INVENTORY_ID) {
				shown.add("slot " + items.getSlottedItems()[0].getSlot());
			} else if (event instanceof OpenInterfaceSidebarEvent window) {
				assertEquals(BankConstants.DEPOSIT_BOX_WINDOW_ID, window.getInterfaceId());
				shown.add("window");
			}
		}
		return shown;
	}

	/**
	 * Clicks an option of the first slot of the deposit box.
	 * @param option The option.
	 */
	private void deposit(int option) {
		int box = BankConstants.DEPOSIT_BOX_INVENTORY_ID;
		chains.getChain(ItemActionEvent.class).handle(player, switch (option) {
		case 1 -> new FirstItemActionEvent(box, COINS, 0);
		case 2 -> new SecondItemActionEvent(box, COINS, 0);
		case 3 -> new ThirdItemActionEvent(box, COINS, 0);
		case 4 -> new FourthItemActionEvent(box, COINS, 0);
		default -> new FifthItemActionEvent(box, COINS, 0);
		});
	}

	/**
	 * Tests that a character is designed once, from the styles and colours
	 * the design screen offers.
	 */
	@Test
	public void testCharacterDesign() {
		int[] male = { 0, 10, 18, 26, 33, 36, 42 }, colours = { 1, 2, 3, 4, 5 };
		design(Gender.FEMALE, male, colours);
		design(Gender.MALE, new int[] { 9, 10, 18, 26, 33, 36, 42 }, colours);
		design(Gender.MALE, male, new int[] { 12, 0, 0, 0, 0 });
		assertFalse(player.hasDesignedCharacter());

		design(Gender.MALE, male, colours);
		assertTrue(player.hasDesignedCharacter());
		assertArrayEquals(colours, player.getAppearance().getColors());
		design(Gender.MALE, male, new int[5]);
		assertArrayEquals(colours, player.getAppearance().getColors(), "only once");
	}

	/**
	 * Accepts a design.
	 * @param gender The gender.
	 * @param style The style.
	 * @param colours The colours.
	 */
	private void design(Gender gender, int[] style, int[] colours) {
		chains.getChain(CharacterDesignEvent.class).handle(player, new CharacterDesignEvent(new Appearance(gender, style, colours)));
	}

	/**
	 * Tests how a command line is split, however many spaces are typed.
	 */
	@Test
	public void testCommands() {
		List<String> run = new ArrayList<>();
		World.getWorld().getCommandDispatcher().register("testcommand",
				(who, command) -> run.add(String.join(",", command.getArguments())));
		for (String line : new String[] { "testcommand", " testcommand  1   2 ", "TestCommand 3", "", "   ", "nosuchcommand 1" }) {
			chains.getChain(CommandEvent.class).handle(player, new CommandEvent(line));
		}
		assertEquals(List.of("", "1,2", "3"), run);
	}

}
