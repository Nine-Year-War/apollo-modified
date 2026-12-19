package org.apollo.game.model;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.StringReader;

import org.apollo.game.model.def.ItemDefinition;
import org.apollo.game.model.def.ItemWeights;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests running: the energy formulas, the run button, disabling running,
 * weight, and the walking queue taking one or two steps a tick.
 */
public class TestRunEnergy {

	/**
	 * Where the test player starts.
	 */
	private static final Position START = new Position(3222, 3222, 0);

	/**
	 * The test player.
	 */
	private Player player;

	/**
	 * Loads item definitions for the items the tests use: up to a rune
	 * platebody, with cannonballs (2) stackable.
	 */
	@BeforeAll
	public static void loadDefinitions() {
		ItemDefinition[] definitions = new ItemDefinition[1128];
		for (int id = 0; id < definitions.length; id++) {
			definitions[id] = new ItemDefinition(id);
		}
		definitions[2].setStackable(true);
		ItemDefinition.init(definitions);
	}

	/**
	 * Creates a fresh player, with no item weights loaded.
	 */
	@BeforeEach
	public void createPlayer() {
		ItemWeights.clear();
		player = new Player(new PlayerCredentials("runner", "password", 0, 0), START);
	}

	/**
	 * Forgets the weights the tests loaded.
	 */
	@AfterEach
	public void clearWeights() {
		ItemWeights.clear();
	}

	/**
	 * Walks the player east for a number of tiles, then runs the walking
	 * queue for a tick.
	 * @param tiles The number of tiles.
	 * @param ctrlClicked Whether the path was ctrl-clicked to run.
	 * @return How many tiles the player moved this tick.
	 */
	private int walkEast(int tiles, boolean ctrlClicked) {
		Position from = player.getPosition();
		WalkingQueue queue = player.getWalkingQueue();
		queue.clear();
		queue.addStep(new Position(from.getX() + tiles, from.getY(), from.getHeight()));
		queue.setRunningQueue(ctrlClicked);
		queue.pulse();
		return player.getPosition().getX() - from.getX();
	}

	/**
	 * Tests the drain and restore formulas.
	 */
	@Test
	public void testFormulas() {
		assertEquals(67, RunEnergy.drain(0));
		assertEquals(100, RunEnergy.drain(32));
		assertEquals(134, RunEnergy.drain(64));
		// heavier than the heaviest drains no faster, lighter than nothing no slower
		assertEquals(134, RunEnergy.drain(200));
		assertEquals(67, RunEnergy.drain(-4.5));
		assertEquals(8, RunEnergy.restore(1));
		assertEquals(24, RunEnergy.restore(99));
	}

	/**
	 * Tests that a player walks a tile a tick, and runs two whilst the run
	 * button is on, paying energy for it, and gets it back when not running.
	 */
	@Test
	public void testRunning() {
		assertEquals(RunEnergy.MAXIMUM, player.getRunEnergy().getEnergy());
		assertFalse(player.getRunEnergy().isEnabled());
		assertEquals(1, walkEast(5, false));

		assertTrue(player.getRunEnergy().setEnabled(true));
		assertEquals(2, walkEast(5, false));
		assertEquals(RunEnergy.MAXIMUM - 67, player.getRunEnergy().getEnergy());

		// a single step left is walked, which costs nothing and restores
		assertEquals(1, walkEast(1, false));
		assertEquals(RunEnergy.MAXIMUM - 67 + 8, player.getRunEnergy().getEnergy());

		// standing still restores, up to the maximum
		player.getWalkingQueue().clear();
		for (int i = 0; i < 20; i++) {
			player.getWalkingQueue().pulse();
		}
		assertEquals(RunEnergy.MAXIMUM, player.getRunEnergy().getEnergy());
	}

	/**
	 * Tests that a ctrl-clicked path runs with the button off.
	 */
	@Test
	public void testCtrlClickRunning() {
		assertEquals(2, walkEast(5, true));
		assertFalse(player.getRunEnergy().isEnabled());
	}

	/**
	 * Tests that running stops, and the button switches off, when the energy
	 * runs out, and that the button does not switch on without energy.
	 */
	@Test
	public void testRunningOut() {
		RunEnergy energy = player.getRunEnergy();
		energy.setEnabled(true);
		energy.setEnergy(100);
		assertEquals(2, walkEast(10, false));
		assertEquals(33, energy.getEnergy());
		assertEquals(2, walkEast(10, false));
		assertEquals(0, energy.getEnergy());
		assertFalse(energy.isEnabled());
		assertEquals(1, walkEast(10, true));

		energy.setEnergy(99);
		assertFalse(energy.setEnabled(true));
		assertFalse(energy.isEnabled());
		energy.setEnergy(100);
		assertTrue(energy.setEnabled(true));
	}

	/**
	 * Tests disabling running, as the dragon scimitar's special does: the
	 * button switches off and stays off, ctrl-clicking does not run, and it
	 * all wears off after the ticks given.
	 */
	@Test
	public void testDisabled() {
		RunEnergy energy = player.getRunEnergy();
		energy.setEnabled(true);
		energy.disable(17);

		assertFalse(energy.isEnabled());
		assertTrue(energy.isDisabled());
		assertEquals(17, energy.getDisabledTicks());
		assertFalse(energy.setEnabled(true));
		assertFalse(energy.isEnabled());
		assertEquals(1, walkEast(5, true));

		// disabling again for less does not shorten it
		energy.disable(3);
		assertEquals(17, energy.getDisabledTicks());

		for (int i = 0; i < 16; i++) {
			World.getWorld().pulse();
		}
		assertTrue(energy.isDisabled());
		assertFalse(energy.setEnabled(true));
		World.getWorld().pulse();
		assertFalse(energy.isDisabled());
		assertTrue(energy.setEnabled(true));
		assertEquals(2, walkEast(5, false));
	}

	/**
	 * Tests the player's weight: carried items, worn items with their own
	 * weight, stacks counting once, and the drain it causes.
	 * @throws IOException never.
	 */
	@Test
	public void testWeight() throws IOException {
		assertEquals(3, ItemWeights.load(new StringReader("""
				# id	carried	worn	name
				1127	9.979	-	Rune platebody
				88	0.3	-4.5	Boots of lightness

				2	0.5	-	Cannonball
				""")));
		assertEquals(9.979, ItemWeights.worn(1127), 1e-9);
		assertEquals(-4.5, ItemWeights.worn(88), 1e-9);
		assertEquals(0, ItemWeights.carried(995), 1e-9);

		player.getInventory().add(1127);
		player.getInventory().add(1127);
		player.getInventory().add(88);
		player.getInventory().add(2, 1000);
		assertEquals(9.979 * 2 + 0.3 + 0.5, player.getWeight(), 1e-9);

		player.getInventory().remove(88);
		player.getEquipment().set(EquipmentConstants.FEET, new Item(88));
		assertEquals(9.979 * 2 - 4.5 + 0.5, player.getWeight(), 1e-9);

		// 15.958 kg drains 67 + 67 * 15 / 64 = 82 a tick
		player.getRunEnergy().setEnabled(true);
		assertEquals(2, walkEast(5, false));
		assertEquals(RunEnergy.MAXIMUM - 82, player.getRunEnergy().getEnergy());
	}

	/**
	 * Tests that a badly formed weights file is refused.
	 */
	@Test
	public void testBadWeights() {
		assertThrows(IOException.class, () -> ItemWeights.load(new StringReader("1127\t9.979\n")));
		assertThrows(IOException.class, () -> ItemWeights.load(new StringReader("1127\theavy\t-\tRune platebody\n")));
	}

	/**
	 * Tests that run energy and the run button are saved with the player.
	 */
	@Test
	public void testSaved() {
		assertTrue(SavedAttributes.names().contains(RunEnergy.ENERGY_ATTRIBUTE));
		assertTrue(SavedAttributes.names().contains(RunEnergy.ENABLED_ATTRIBUTE));
		// saved games load numbers as longs
		player.setAttribute(RunEnergy.ENERGY_ATTRIBUTE, 4321L);
		assertEquals(4321, player.getRunEnergy().getEnergy());
		assertEquals(43, player.getRunEnergy().getPercent());
	}

	/**
	 * Tests that setting the same movement animations again does not update
	 * the player's appearance, and different ones do.
	 */
	@Test
	public void testMovementAnimations() {
		player.getBlockSet().clear();
		player.setMovementAnimations(MovementAnimations.of(808, 819, 824));
		assertEquals(MovementAnimations.DEFAULT, player.getMovementAnimations());
		assertEquals(0, player.getBlockSet().size());

		MovementAnimations whip = MovementAnimations.of(1832, 1660, 1661);
		player.setMovementAnimations(whip);
		assertEquals(whip, player.getMovementAnimations());
		assertEquals(1, player.getBlockSet().size());
		assertEquals(823, whip.standTurn());
	}

}
