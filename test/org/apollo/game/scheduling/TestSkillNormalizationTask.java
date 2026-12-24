package org.apollo.game.scheduling;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.Skill;
import org.apollo.game.model.SkillSet;
import org.apollo.game.model.skill.SkillAdapter;
import org.apollo.game.scheduling.impl.SkillNormalizationTask;
import org.apollo.security.PlayerCredentials;
import org.apollo.util.CharacterRepository;
import org.junit.jupiter.api.Test;

/**
 * Tests that players heal, and that their other skills go back to normal, with
 * no plugin loaded.
 */
public final class TestSkillNormalizationTask {

	/**
	 * How often a skill moves a level.
	 */
	private static final int MINUTE = 100;

	/**
	 * The players in the world.
	 */
	private final CharacterRepository<Player> players = new CharacterRepository<>(200);

	/**
	 * The current tick.
	 */
	private long tick = 1;

	/**
	 * The task.
	 */
	private final SkillNormalizationTask task = new SkillNormalizationTask(players, () -> tick);

	/**
	 * Adds a player with half their Hitpoints.
	 * @return The player.
	 */
	private Player join() {
		Player player = new Player(new PlayerCredentials("p" + players.size(), "pw", 0, 0), new Position(3222, 3222));
		assertTrue(players.add(player));
		player.getSkillSet().setSkill(Skill.HITPOINTS, new Skill(SkillSet.getExperienceForLevel(50), 25, 50));
		return player;
	}

	/**
	 * Gets a player's Hitpoints.
	 * @param player The player.
	 * @return The current level.
	 */
	private static int hitpoints(Player player) {
		return player.getSkillSet().getSkill(Skill.HITPOINTS).getCurrentLevel();
	}

	/**
	 * Runs the task for some ticks.
	 * @param ticks How many.
	 */
	private void run(int ticks) {
		for (int i = 0; i < ticks; i++) {
			tick++;
			task.execute();
		}
	}

	/**
	 * Tests that every player heals one Hitpoint a minute, whatever their
	 * index and whenever the minute starts, and two if they heal rapidly.
	 */
	@Test
	public void testOnceAMinute() {
		List<Player> everyone = new ArrayList<>();
		for (int i = 0; i < 120; i++) {
			everyone.add(join());
		}
		everyone.get(7).getSkillSet().setRapidRecovery(Skill.HITPOINTS, true);
		run(37);
		int[] before = everyone.stream().mapToInt(TestSkillNormalizationTask::hitpoints).toArray();
		for (int minute = 1; minute <= 3; minute++) {
			run(MINUTE);
			for (int i = 0; i < before.length; i++) {
				assertEquals(before[i] + minute * (i == 7 ? 2 : 1), hitpoints(everyone.get(i)), "player " + i);
			}
		}
	}

	/**
	 * Tests that the work is spread: with 120 players, no tick has more than
	 * three of them to see to.
	 */
	@Test
	public void testSpread() {
		int[] updates = new int[1];
		for (int i = 0; i < 120; i++) {
			join().getSkillSet().addListener(new SkillAdapter() {

				@Override
				public void skillUpdated(SkillSet set, int id, Skill skill) {
					updates[0]++;
				}

			});
		}
		int total = 0;
		for (int i = 0; i < MINUTE; i++) {
			updates[0] = 0;
			run(1);
			assertTrue(updates[0] <= 3, updates[0] + " on one tick");
			total += updates[0];
		}
		assertEquals(120, total);
	}

	/**
	 * Tests that the dead do not heal: a player with no Hitpoints left is dead
	 * until they respawn.
	 */
	@Test
	public void testDead() {
		Player player = join();
		player.getSkillSet().setSkill(Skill.HITPOINTS, new Skill(SkillSet.getExperienceForLevel(50), 0, 50));
		player.getSkillSet().setRapidRecovery(Skill.HITPOINTS, true);
		run(5 * MINUTE);
		assertEquals(0, hitpoints(player));
		assertTrue(player.isDead());
	}

	/**
	 * Tests players leaving, and one who takes their index: nobody is seen to
	 * once they have left.
	 */
	@Test
	public void testLeaving() {
		Player first = join(), second = join();
		run(MINUTE);
		assertEquals(26, hitpoints(first));
		players.remove(first);
		run(MINUTE);
		assertEquals(26, hitpoints(first));
		assertEquals(27, hitpoints(second));
		Player third = join();
		run(MINUTE);
		assertEquals(26, hitpoints(first));
		assertEquals(26, hitpoints(third));
	}

}
