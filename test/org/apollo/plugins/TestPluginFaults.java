package org.apollo.plugins;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.game.model.def.ItemDefinition;
import org.apollo.game.model.region.GroundItem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Makes the plugins go wrong at every point of a killing blow: each call to
 * each of their methods, one at a time, raises an {@link Error}. Whichever it
 * is may cost the two in the fight that one attack, and nothing else: nobody
 * is left without Hitpoints yet not dying, nothing they had is doubled, and
 * everyone else's hits land and poison hurts as before.
 */
public final class TestPluginFaults {

	/**
	 * How many ticks a player gets to come back to life: the death itself,
	 * and the time it may take to notice one that never started.
	 */
	private static final int TICKS = 20;

	/**
	 * How many calls to one method are made to fail, at most: the first ones,
	 * one a run. Those called more often look something up, over and over.
	 */
	private static final int CALLS = 12;

	/**
	 * Where the target stands.
	 */
	private static final Position HERE = new Position(3222, 3223);

	/**
	 * What the target has, a sword, and what they leave behind.
	 */
	private static final int SWORD = 1277, BONES = 526;

	/**
	 * Wraps every method of the plugins' modules: {@code $calls} counts the
	 * calls to each, and the one that {@code $fault} names raises.
	 */
	private static final String WRAP = """
			def modules_in(parent, seen = [])
			  return seen if seen.include?(parent)
			  seen << parent
			  parent.constants(false).each do |name|
			    child = parent.const_get(name)
			    modules_in(child, seen) if child.instance_of?(Module) and child.inspect.start_with?("#{parent.inspect}::")
			  end
			  seen
			end
			$calls = Hash.new(0)
			$fault = nil
			$unwrapped = [Combat, Prayer, Magic, Areas].flat_map { |m| modules_in(m) }.flat_map do |mod|
			  mod.singleton_methods(false).map do |name|
			    whole, key = mod.method(name), "#{mod}.#{name}"
			    mod.define_singleton_method(name) do |*args, **options, &block|
			      $calls[key] += 1
			      raise java.lang.NoSuchMethodError.new("#{key}, for this test") if $fault == [key, $calls[key]]
			      whole.call(*args, **options, &block)
			    end
			    [mod, name, whole]
			  end
			end
			""";

	/**
	 * The loggers of what is made to go wrong, quiet for the test: they are
	 * kept here, or they would be forgotten along with their level.
	 */
	private final List<Logger> loggers = List.of(Logger.getLogger("org.apollo.plugins"),
			Logger.getLogger("org.apollo.game.scheduling.Scheduler"), Logger.getLogger("org.apollo.plugins.combat"));

	/**
	 * What went wrong that should not have.
	 */
	private final List<String> problems = new ArrayList<>();

	/**
	 * Has every method of the plugins listen for its turn to fail, and starts
	 * the tasks that serve everyone, every five ticks at least.
	 * @throws IOException if a script cannot be read.
	 */
	@BeforeEach
	public void wrap() throws IOException {
		ItemDefinition[] definitions = new ItemDefinition[7000];
		for (int id = 0; id < definitions.length; id++) {
			definitions[id] = new ItemDefinition(id);
		}
		ItemDefinition.init(definitions);
		loggers.forEach(logger -> logger.setLevel(Level.OFF));
		CombatScripts.load().runScriptlet(WRAP);
		CombatScripts.load().runScriptlet("$tasks = $scheduled.map { |args, block| ProcScheduledTask.new([args[0], 5].min, true, block) }; "
				+ "$tasks.each { |task| World.world.schedule(task) }");
	}

	/**
	 * Puts the plugins back as they were, and stops those tasks.
	 * @throws IOException if a script cannot be read.
	 */
	@AfterEach
	public void unwrap() throws IOException {
		CombatScripts.load().runScriptlet("$tasks.each(&:stop); $unwrapped.each { |mod, name, whole| mod.define_singleton_method(name, whole) }; Kernel.srand");
		loggers.forEach(logger -> logger.setLevel(null));
	}

	/**
	 * Tests a killing blow with a sword, struck at once.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testMelee() throws IOException {
		check("Combat.resolve_hit($attacker, $target, 9, Combat::Weapons.stance_for($attacker).style)");
	}

	/**
	 * Tests two arrows, of which the first kills.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testRanged() throws IOException {
		check("Combat::Hits.queue(1, $attacker, $target, [9, 9], Combat::Weapons.stance_for($attacker).style, ammo: Combat::Ammo::POISON.keys.first)");
	}

	/**
	 * Tests a spell that kills.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testMagic() throws IOException {
		check("Combat::Hits.queue(1, $attacker, $target, [9], Combat::Magic::STYLE, nil, "
				+ "Combat::Magic::Cast.new(spell: Magic::Spells.find(:ice_barrage), hit: true, impact: Graphic.new(369, 0, 0)))");
	}

	/**
	 * Tests poison that kills.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testPoison() throws IOException {
		check("Combat::Poison.inflict($target, 9, $attacker)");
	}

	/**
	 * Has the attacker kill the target, time after time, with one more call
	 * failing each time.
	 * @param blow The blow, as a script.
	 * @throws IOException if a script cannot be read.
	 */
	private void check(String blow) throws IOException {
		CombatScripts.load().runScriptlet("$fault = nil");
		kill(blow, "nothing");
		assertEquals(List.of(), problems, "with nothing going wrong");

		@SuppressWarnings("unchecked")
		List<List<Object>> calls = List.copyOf((List<List<Object>>) CombatScripts.load()
				.runScriptlet("$calls.flat_map { |key, count| (1..[count, " + CALLS + "].min).map { |call| [key, call] } }"));
		assertTrue(calls.size() > 50, "only " + calls.size() + " calls to make fail");
		for (List<Object> call : calls) {
			CombatScripts.load().put("$fault", call);
			CombatScripts.load().runScriptlet("$fault = $fault.to_a");
			kill(blow, call.get(0) + " (call " + call.get(1) + ")");
		}
		assertEquals(List.of(), problems, problems.size() + " of " + calls.size() + " faults");
	}

	/**
	 * Has the attacker, who prays Smite, kill the target, who prays
	 * Retribution, with a bystander about, and notes what is wrong afterwards.
	 * @param blow The blow, as a script.
	 * @param fault What fails.
	 * @throws IOException if a script cannot be read.
	 */
	private void kill(String blow, String fault) throws IOException {
		CombatScripts.load().runScriptlet("$armed = $fault; $fault = nil");
		try (CombatHarness fight = new CombatHarness(new Position(3222, 3222), HERE)) {
			World.getWorld().getRegionRepository().createSquare(50, 50);
			Player bystander = fight.join("bystander", new Position(3230, 3230));
			fight.target.getInventory().set(0, new Item(SWORD));
			fight.ruby.runScriptlet("""
					[$attacker, $target, $bystander].each do |player|
					  [Skill::HITPOINTS, Skill::PRAYER].each { |id| player.skill_set.set_skill(id, Skill.new(13034431, 99, 99)) }
					end
					$target.skill_set.set_skill(Skill::HITPOINTS, Skill.new(13034431, 9, 99))
					Prayer.activate($attacker, Prayer::BY_KEY.fetch(:smite))
					Prayer.activate($target, Prayer::BY_KEY.fetch(:retribution))
					Kernel.srand(1)
					$calls.clear
					$fault = $armed
					""");
			fight.ruby.runScriptlet("safely('a blow') { " + blow + " }");
			fight.ticks(blow.contains("Poison") ? 30 + TICKS : TICKS);
			fight.ruby.runScriptlet("$fault = nil");

			for (Player player : List.of(fight.attacker, fight.target)) {
				if (player.isDead() || Boolean.TRUE.equals(player.getAttribute("combat.dying"))) {
					problems.add(fault + ": " + player.getName() + " is left dead");
				}
			}
			long swords = fight.target.getInventory().getAmount(SWORD) + World.getWorld().getGroundItems().getItems(HERE).stream()
					.map(GroundItem::getId).filter(id -> id == SWORD).count();
			if (swords > 1) {
				problems.add(fault + ": the target's sword is doubled");
			}
			if (World.getWorld().getGroundItems().getItems(HERE).stream().filter(item -> item.getId() == BONES).count() > 1) {
				problems.add(fault + ": the target died twice");
			}

			if (!Boolean.TRUE.equals(fight.ruby.runScriptlet("$tasks.size >= 4 and $tasks.all?(&:running?)"))) {
				problems.add(fault + ": a task that serves everyone has stopped");
			}
			fight.ruby.runScriptlet("Combat::Hits.queue(1, $attacker, $bystander, [5], Combat::Weapons.stance_for($attacker).style)");
			fight.ticks(2);
			if (hitpoints(bystander) != 94) {
				problems.add(fault + ": hits no longer land");
			}
			fight.ruby.runScriptlet("Combat::Poison.inflict($bystander, 5)");
			fight.ticks(31);
			if (hitpoints(bystander) != 89) {
				problems.add(fault + ": poison no longer hurts");
			}
		}
	}

	/**
	 * Gets a player's Hitpoints.
	 * @param player The player.
	 * @return The level.
	 */
	private static int hitpoints(Player player) {
		return player.getSkillSet().getSkill(org.apollo.game.model.Skill.HITPOINTS).getCurrentLevel();
	}

}
