package org.apollo.game.model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.apollo.game.model.skill.SkillAdapter;
import org.junit.jupiter.api.Test;

/**
 * Tests the {@link SkillSet}: levels and experience against known values, and
 * levels going back to normal.
 */
public class TestSkillSet {

	/**
	 * Creates a skill set with the given maximum levels; other skills are at
	 * their defaults.
	 * @param levels Pairs of skill id and level.
	 * @return The skill set.
	 */
	private static SkillSet withLevels(int... levels) {
		SkillSet skills = new SkillSet();
		for (int i = 0; i < levels.length; i += 2) {
			int level = levels[i + 1];
			skills.setSkill(levels[i], new Skill(SkillSet.getExperienceForLevel(level), level, level));
		}
		return skills;
	}

	/**
	 * Tests the combat level of new, maxed and mixed accounts.
	 */
	@Test
	public void testCombatLevel() {
		assertEquals(3, new SkillSet().getCombatLevel(), "a new player");

		SkillSet maxed = withLevels(Skill.ATTACK, 99, Skill.STRENGTH, 99, Skill.DEFENCE, 99, Skill.HITPOINTS, 99,
				Skill.PRAYER, 99, Skill.RANGED, 99, Skill.MAGIC, 99);
		assertEquals(126, maxed.getCombatLevel(), "every combat skill at 99");

		// 0.25 * (60 + 65 + 21) + 0.325 * (60 + 70) = 36.5 + 42.25 = 78.75
		SkillSet melee = withLevels(Skill.ATTACK, 60, Skill.STRENGTH, 70, Skill.DEFENCE, 60, Skill.HITPOINTS, 65,
				Skill.PRAYER, 43);
		assertEquals(78, melee.getCombatLevel(), "a melee account");

		// 0.25 * (1 + 10 + 0) + 0.325 * floor(99 * 1.5) = 2.75 + 48.1 = 50.85
		assertEquals(50, withLevels(Skill.RANGED, 99).getCombatLevel(), "a ranged pure");

		// ranged and magic round their 1.5 times level down: floor(1.5 * 41) = 61
		// 0.25 * 11 + 0.325 * 61 = 2.75 + 19.825 = 22.575
		assertEquals(22, withLevels(Skill.MAGIC, 41).getCombatLevel(), "an odd magic level");
	}

	/**
	 * Tests the experience levels need, against the game's own table.
	 */
	@Test
	public void testExperienceTable() {
		int[][] known = { { 1, 0 }, { 2, 83 }, { 3, 174 }, { 10, 1154 }, { 50, 101333 }, { 70, 737627 }, { 92, 6517253 }, { 99, 13034431 } };
		for (int[] entry : known) {
			assertEquals(entry[1], SkillSet.getExperienceForLevel(entry[0]), "level " + entry[0]);
			assertEquals(entry[0], SkillSet.getLevelForExperience(entry[1]));
		}
		for (int level = 2; level <= 99; level++) {
			double needed = SkillSet.getExperienceForLevel(level);
			assertEquals(level - 1, SkillSet.getLevelForExperience(needed - 0.1), "just short of level " + level);
			assertEquals(level, SkillSet.getLevelForExperience(needed));
		}
		assertEquals(99, SkillSet.getLevelForExperience(SkillSet.MAXIMUM_EXP));
	}

	/**
	 * Tests that a level gained raises the current level with it, and that
	 * experience stops at its limit.
	 */
	@Test
	public void testAddExperience() {
		SkillSet skills = new SkillSet();
		skills.setSkill(Skill.ATTACK, new Skill(0, 4, 1)); // boosted
		skills.addExperience(Skill.ATTACK, 82.9);
		assertEquals(1, skills.getSkill(Skill.ATTACK).getMaximumLevel());
		skills.addExperience(Skill.ATTACK, 91.1);
		assertEquals(3, skills.getSkill(Skill.ATTACK).getMaximumLevel());
		assertEquals(6, skills.getSkill(Skill.ATTACK).getCurrentLevel());
		skills.addExperience(Skill.ATTACK, 1e12);
		assertEquals(SkillSet.MAXIMUM_EXP, skills.getSkill(Skill.ATTACK).getExperience());
		assertEquals(99, skills.getSkill(Skill.ATTACK).getMaximumLevel());
	}

	/**
	 * Tests normalizing: a drained level comes back by one and a boosted one
	 * wears off by one, until they are normal. Prayer points only come back
	 * by praying.
	 */
	@Test
	public void testNormalize() {
		SkillSet skills = withLevels(Skill.ATTACK, 50, Skill.STRENGTH, 50, Skill.HITPOINTS, 50, Skill.PRAYER, 50);
		drain(skills, Skill.ATTACK, 48);
		drain(skills, Skill.STRENGTH, 51);
		drain(skills, Skill.HITPOINTS, 10);
		drain(skills, Skill.PRAYER, 10);
		double experience = skills.getSkill(Skill.ATTACK).getExperience();
		int[][] expected = { { 49, 50, 11 }, { 50, 50, 12 }, { 50, 50, 13 } };
		for (int[] levels : expected) {
			skills.normalize();
			assertEquals(levels[0], level(skills, Skill.ATTACK));
			assertEquals(levels[1], level(skills, Skill.STRENGTH));
			assertEquals(levels[2], level(skills, Skill.HITPOINTS));
		}
		assertEquals(10, level(skills, Skill.PRAYER));
		assertEquals(experience, skills.getSkill(Skill.ATTACK).getExperience());
		assertEquals(50, skills.getSkill(Skill.ATTACK).getMaximumLevel());
	}

	/**
	 * Tests the extra turn of skills that recover rapidly: only theirs, and
	 * only up. A boost wears off no faster.
	 */
	@Test
	public void testRapidRecovery() {
		SkillSet skills = withLevels(Skill.ATTACK, 50, Skill.STRENGTH, 50, Skill.HITPOINTS, 50, Skill.PRAYER, 50);
		drain(skills, Skill.ATTACK, 40);
		drain(skills, Skill.STRENGTH, 60);
		drain(skills, Skill.HITPOINTS, 40);
		drain(skills, Skill.PRAYER, 40);
		skills.normalizeRapid();
		assertEquals(40, level(skills, Skill.ATTACK), "nothing recovers rapidly yet");

		for (int skill : new int[] { Skill.ATTACK, Skill.STRENGTH, Skill.PRAYER }) {
			skills.setRapidRecovery(skill, true);
		}
		skills.normalizeRapid();
		assertEquals(41, level(skills, Skill.ATTACK));
		assertEquals(60, level(skills, Skill.STRENGTH));
		assertEquals(40, level(skills, Skill.HITPOINTS));
		assertEquals(40, level(skills, Skill.PRAYER));

		skills.setRapidRecovery(Skill.ATTACK, false);
		skills.normalizeRapid();
		assertEquals(41, level(skills, Skill.ATTACK));
		assertThrows(IndexOutOfBoundsException.class, () -> skills.setRapidRecovery(skills.size(), true));
	}

	/**
	 * Tests a listener that fails, however badly: the skill is set, and the
	 * other listeners hear of it.
	 */
	@Test
	public void testFailingListener() {
		SkillSet skills = new SkillSet();
		List<String> heard = new ArrayList<>();
		skills.addListener(new SkillAdapter() {

			@Override
			public void skillUpdated(SkillSet set, int id, Skill skill) {
				throw new NoSuchMethodError("for this test");
			}

			@Override
			public void levelledUp(SkillSet set, int id, Skill skill) {
				throw new IllegalStateException("for this test");
			}

			@Override
			public void skillsUpdated(SkillSet set) {
				throw new NoSuchMethodError("for this test");
			}

		});
		skills.addListener(new SkillAdapter() {

			@Override
			public void skillUpdated(SkillSet set, int id, Skill skill) {
				heard.add("updated");
			}

			@Override
			public void levelledUp(SkillSet set, int id, Skill skill) {
				heard.add("levelled up");
			}

			@Override
			public void skillsUpdated(SkillSet set) {
				heard.add("all updated");
			}

		});
		skills.addExperience(Skill.ATTACK, 100);
		skills.forceRefresh();
		assertEquals(List.of("updated", "levelled up", "all updated"), heard);
		assertEquals(2, level(skills, Skill.ATTACK));
	}

	/**
	 * Sets a skill's current level.
	 * @param skills The skills.
	 * @param id The skill's id.
	 * @param level The level.
	 */
	private static void drain(SkillSet skills, int id, int level) {
		Skill skill = skills.getSkill(id);
		skills.setSkill(id, new Skill(skill.getExperience(), level, skill.getMaximumLevel()));
	}

	/**
	 * Gets a skill's current level.
	 * @param skills The skills.
	 * @param id The skill's id.
	 * @return The level.
	 */
	private static int level(SkillSet skills, int id) {
		return skills.getSkill(id).getCurrentLevel();
	}

}
