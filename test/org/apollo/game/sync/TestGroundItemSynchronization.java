package org.apollo.game.sync;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

import org.apollo.game.event.Event;
import org.apollo.game.event.impl.PlayerSynchronizationEvent;
import org.apollo.game.event.impl.RegionChangeEvent;
import org.apollo.game.event.impl.RegionUpdateEvent;
import org.apollo.game.event.impl.RegionUpdateEvent.AddGroundItem;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.game.model.def.ItemDefinition;
import org.apollo.game.model.region.GroundItems;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests ground items through the game's own client synchronization: sent
 * after the player's update (so the client is on its new map and plane),
 * everything on the first tick, then only changes.
 */
public class TestGroundItemSynchronization {

	/**
	 * Where the player stands.
	 */
	private static final Position HERE = new Position(3222, 3222);

	/**
	 * The player.
	 */
	private Player player;

	/**
	 * Loads definitions and a map square, and puts a player in the world.
	 */
	@BeforeEach
	public void setUp() {
		ItemDefinition[] definitions = new ItemDefinition[2000];
		for (int id = 0; id < definitions.length; id++) {
			definitions[id] = new ItemDefinition(id);
		}
		ItemDefinition.init(definitions);
		World.getWorld().getRegionRepository().createSquare(50, 50);
		World.getWorld().getGroundItems().clear();
		player = new Player(new PlayerCredentials("synced", "pw", 0, 0), HERE);
		assertTrue(World.getWorld().getPlayerRepository().add(player));
	}

	/**
	 * Takes the player, the map and its items out of the world again.
	 */
	@AfterEach
	public void tearDown() {
		World.getWorld().getPlayerRepository().remove(player);
		World.getWorld().getRegionRepository().clear();
		World.getWorld().getGroundItems().clear();
	}

	/**
	 * Runs a tick's synchronization, as the game service does, and takes
	 * the events the player was sent.
	 * @return The events, in order.
	 * @throws ReflectiveOperationException if the events cannot be read.
	 */
	@SuppressWarnings("unchecked")
	private List<Event> synchronize() throws ReflectiveOperationException {
		new SequentialClientSynchronizer().synchronize();
		World.getWorld().getGroundItems().endTick();
		Field field = Player.class.getDeclaredField("queuedEvents");
		field.setAccessible(true);
		Queue<Event> queued = (Queue<Event>) field.get(player);
		List<Event> events = new ArrayList<>(queued);
		queued.clear();
		return events;
	}

	/**
	 * Gets the index of the first event of a kind.
	 * @param events The events.
	 * @param kind The kind.
	 * @return The index, or -1.
	 */
	private static int indexOf(List<Event> events, Class<? extends Event> kind) {
		for (int i = 0; i < events.size(); i++) {
			if (kind.isInstance(events.get(i))) {
				return i;
			}
		}
		return -1;
	}

	/**
	 * Tests the first tick (the map loads: everything is sent, after the
	 * player's update) and the next (only what changed).
	 * @throws ReflectiveOperationException if the events cannot be read.
	 */
	@Test
	public void testSentAfterThePlayerUpdate() throws ReflectiveOperationException {
		GroundItems ground = World.getWorld().getGroundItems();
		ground.drop(player, 1277, 1, HERE);

		List<Event> events = synchronize();
		int region = indexOf(events, RegionChangeEvent.class);
		int update = indexOf(events, PlayerSynchronizationEvent.class);
		int items = indexOf(events, RegionUpdateEvent.class);
		assertTrue(region >= 0 && region < update && update < items, "map, then player, then items: " + events);
		assertEquals(List.of(new AddGroundItem(1277, 1, 3222, 3222)), ((RegionUpdateEvent) events.get(items)).getOperations());
		assertEquals(0, player.getGroundItemPlane());

		assertEquals(-1, indexOf(synchronize(), RegionUpdateEvent.class), "nothing new");

		ground.drop(player, 1279, 1, new Position(3223, 3222));
		events = synchronize();
		assertEquals(1, events.stream().filter(RegionUpdateEvent.class::isInstance).count());
		assertEquals(List.of(new AddGroundItem(1279, 1, 3223, 3222)),
				((RegionUpdateEvent) events.get(indexOf(events, RegionUpdateEvent.class))).getOperations(), "only the new one");
	}

}
