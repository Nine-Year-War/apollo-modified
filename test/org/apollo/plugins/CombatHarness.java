package org.apollo.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;

import org.apollo.game.model.EquipmentConstants;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.security.PlayerCredentials;
import org.apollo.util.CharacterRepository;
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
		ruby.runScriptlet("Combat::Hits.clear; Combat::Skulls.clear");
		attacker = new Player(new PlayerCredentials("harness1", "pw", 0, 0), from);
		target = new Player(new PlayerCredentials("harness2", "pw", 0, 0), to);
		CharacterRepository<Player> repository = World.getWorld().getPlayerRepository();
		assertTrue(repository.add(attacker) && repository.add(target));
		ruby.put("$attacker", attacker);
		ruby.put("$target", target);
		ruby.runScriptlet("Combat::State.set($target, Combat::State::AUTO_RETALIATE, false)");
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
		attacker.getWalkingQueue().pulse();
		target.getWalkingQueue().pulse();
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
		attacker.stopAction();
		target.stopAction();
		World.getWorld().getPidOrder().remove(attacker);
		World.getWorld().getPidOrder().remove(target);
		World.getWorld().getPlayerRepository().remove(attacker);
		World.getWorld().getPlayerRepository().remove(target);
		ruby.runScriptlet("Combat::Hits.clear; Combat::Skulls.clear");
	}

	/**
	 * The weapon and ammo slots, for brevity.
	 */
	static final int WEAPON = EquipmentConstants.WEAPON, ARROWS = EquipmentConstants.ARROWS;

}
