package org.apollo.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

import org.apollo.game.event.Event;
import org.apollo.game.event.impl.ServerMessageEvent;
import org.apollo.game.model.EquipmentConstants;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.game.model.World.RegistrationStatus;
import org.apollo.security.PlayerCredentials;
import org.jruby.embed.ScriptingContainer;

/**
 * Two players in the world, fighting through the real CombatAction,
 * scheduler and walking queues, tick by tick in the order a game tick runs
 * them: packets (an Attack click), scheduled tasks, movement.
 */
final class CombatHarness implements AutoCloseable {

	/**
	 * The Ruby runtime holding the combat and prayer plugins.
	 */
	final ScriptingContainer ruby;

	/**
	 * The attacker and the target.
	 */
	final Player attacker, target;

	/**
	 * Puts an attacker and a target in the world, the target with auto
	 * retaliate off so only the attacker attacks.
	 * @param from Where the attacker stands.
	 * @param to Where the target stands.
	 * @throws IOException if a script cannot be read.
	 */
	CombatHarness(Position from, Position to) throws IOException {
		ruby = CombatScripts.load();
		ruby.runScriptlet("Combat::Hits.clear; Combat::Skulls.clear; Combat::Poison.forget_all");
		attacker = new Player(new PlayerCredentials("harness1", "pw", 0, 0), from);
		target = new Player(new PlayerCredentials("harness2", "pw", 0, 0), to);
		assertEquals(RegistrationStatus.OK, World.getWorld().register(attacker));
		assertEquals(RegistrationStatus.OK, World.getWorld().register(target));
		ruby.put("$attacker", attacker);
		ruby.put("$target", target);
		ruby.runScriptlet("Combat::State.set($target, Combat::State::AUTO_RETALIATE, false)");
	}

	/**
	 * Players who joined the two.
	 */
	private final List<Player> others = new ArrayList<>();

	/**
	 * Puts another player in the world, with auto retaliate off. Everyone sees
	 * everyone from then on.
	 * @param name Their name, also the Ruby global they can be found by.
	 * @param at Where they stand.
	 * @return The player.
	 */
	Player join(String name, Position at) {
		Player player = new Player(new PlayerCredentials(name, "pw", 0, 0), at);
		assertEquals(RegistrationStatus.OK, World.getWorld().register(player));
		others.add(player);
		ruby.put("$" + name, player);
		ruby.runScriptlet("Combat::State.set($" + name + ", Combat::State::AUTO_RETALIATE, false)");
		see();
		return player;
	}

	/**
	 * Lets everyone see everyone, as synchronization would.
	 */
	void see() {
		List<Player> everyone = everyone();
		for (Player player : everyone) {
			player.getLocalPlayerList().clear();
			everyone.stream().filter(other -> other != player).forEach(player.getLocalPlayerList()::add);
		}
	}

	/**
	 * Gets everyone in the fight.
	 * @return The attacker, the target, and those who joined.
	 */
	private List<Player> everyone() {
		List<Player> everyone = new ArrayList<>(List.of(attacker, target));
		everyone.addAll(others);
		return everyone;
	}

	/**
	 * Takes what a player has been sent since this was last asked: with no
	 * client to send it to, it waits in a queue.
	 * @param player The player.
	 * @return The events, oldest first.
	 */
	@SuppressWarnings("unchecked")
	static List<Event> sent(Player player) {
		try {
			Field field = Player.class.getDeclaredField("queuedEvents");
			field.setAccessible(true);
			Queue<Event> queue = (Queue<Event>) field.get(player);
			List<Event> events = new ArrayList<>(queue);
			queue.clear();
			return events;
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	/**
	 * Takes the chat box messages a player has been sent since anything they
	 * were sent was last asked for.
	 * @param player The player.
	 * @return The messages, oldest first.
	 */
	static List<String> messages(Player player) {
		return sent(player).stream().filter(ServerMessageEvent.class::isInstance)
				.map(event -> ((ServerMessageEvent) event).getMessage()).toList();
	}

	/**
	 * Runs a game tick: the attacker clicks Attack first if asked, then the
	 * scheduled tasks run and the players move.
	 * @param clickAttack Whether the attacker clicks Attack on the target.
	 * @return The tick.
	 */
	long tick(boolean clickAttack) {
		if (clickAttack) {
			ruby.runScriptlet("Combat.start($attacker, $target)");
		}
		World.getWorld().pulse();
		everyone().forEach(player -> player.getWalkingQueue().pulse());
		return World.getWorld().getTick();
	}

	/**
	 * Runs ticks without clicking.
	 * @param ticks How many.
	 * @return The last tick.
	 */
	long ticks(int ticks) {
		long tick = World.getWorld().getTick();
		for (int i = 0; i < ticks; i++) {
			tick = tick(false);
		}
		return tick;
	}

	/**
	 * Gets the tick the attacker last attacked on.
	 * @return The tick, or -1 if it has not attacked.
	 */
	long lastAttack() {
		Object tick = attacker.getAttribute("combat.attack_anim_tick");
		return tick instanceof Number number ? number.longValue() : -1;
	}

	/**
	 * Wields an item, or a stack of one.
	 * @param player The player.
	 * @param slot The equipment slot.
	 * @param id The item id.
	 * @param amount The amount.
	 */
	static void wield(Player player, int slot, int id, int amount) {
		player.getEquipment().set(slot, new Item(id, amount));
	}

	/**
	 * Gets the amount of the item in an equipment slot.
	 * @param player The player.
	 * @param slot The slot.
	 * @return The amount, 0 if the slot is empty.
	 */
	static int amount(Player player, int slot) {
		Item item = player.getEquipment().get(slot);
		return item == null ? 0 : item.getAmount();
	}

	/**
	 * Gets whether the attacker is still fighting.
	 * @return {@code true} if its action is a fight.
	 */
	boolean fighting() {
		return Boolean.TRUE.equals(ruby.runScriptlet("$attacker.action.is_a?(Combat::CombatAction)"));
	}

	/**
	 * Gets the attacks whose hits are still in the air.
	 * @return The number.
	 */
	long pending() {
		return ((Number) ruby.runScriptlet("Combat::Hits.pending")).longValue();
	}

	/**
	 * Ends the fight, takes the players out of the world and clears the map.
	 */
	@Override
	public void close() {
		World.getWorld().getRegionRepository().clear();
		World.getWorld().getGroundItems().clear();
		for (Player player : everyone()) {
			player.stopAction();
			if (player.isActive()) { // a test may have had them leave
				World.getWorld().unregister(player);
			}
		}
		ruby.runScriptlet("Combat::Hits.clear; Combat::Skulls.clear; Combat::Poison.forget_all");
	}

	/**
	 * The weapon and ammo slots, for brevity.
	 */
	static final int WEAPON = EquipmentConstants.WEAPON, ARROWS = EquipmentConstants.ARROWS;

}
