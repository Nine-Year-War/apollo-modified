package org.apollo.game.model;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.game.model.skill.SkillListener;

/**
 * Represents the set of the player's skills.
 * @author Graham
 */
public final class SkillSet {

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(SkillSet.class.getName());

	/**
	 * The number of skills.
	 */
	private static final int SKILL_COUNT = 21;

	/**
	 * The maximum allowed experience.
	 */
	public static final double MAXIMUM_EXP = 200000000;

	/**
	 * The highest level a skill can be trained to.
	 */
	public static final int MAXIMUM_LEVEL = 99;

	/**
	 * The experience each level needs, by level (there is no level 0). Worked
	 * out once: levels are looked up with every hit in a fight.
	 */
	private static final int[] EXPERIENCE = new int[MAXIMUM_LEVEL + 1];

	static {
		int points = 0;
		for (int level = 2; level <= MAXIMUM_LEVEL; level++) {
			int previous = level - 1;
			points += (int) Math.floor(previous + 300.0 * Math.pow(2.0, previous / 7.0));
			EXPERIENCE[level] = points / 4;
		}
	}

	/**
	 * A list of skill listeners.
	 */
	private final List<SkillListener> listeners = new ArrayList<SkillListener>();

	/**
	 * The skills.
	 */
	private final Skill[] skills = new Skill[SKILL_COUNT];

	/**
	 * Whether each skill recovers rapidly.
	 */
	private final boolean[] rapidRecovery = new boolean[SKILL_COUNT];

	/**
	 * A flag indicating if events are being fired.
	 */
	private boolean firingEvents = true;

	/**
	 * Creates the skill set.
	 */
	public SkillSet() {
		init();
	}

	/**
	 * Gets the number of skills.
	 * @return The number of skills.
	 */
	public int size() {
		return skills.length;
	}

	/**
	 * Initialises the skill set.
	 */
	private void init() {
		for (int i = 0; i < skills.length; i++) {
			if (i == Skill.HITPOINTS) {
				skills[i] = new Skill(1154, 10, 10);
			} else {
				skills[i] = new Skill(0, 1, 1);
			}
			// DO NOT CALL notifyXXX here!!
		}
	}

	/**
	 * Gets a skill by its id.
	 * @param id The id.
	 * @return The skill.
	 * @throws IndexOutOfBoundsException if the id is out of bounds.
	 */
	public Skill getSkill(int id) {
		checkBounds(id);
		return skills[id];
	}

	/**
	 * Adds experience to the specified skill.
	 * @param id The skill id.
	 * @param experience The amount of experience.
	 */
	public void addExperience(int id, double experience) {
		checkBounds(id);

		Skill old = skills[id];

		double newExperience = old.getExperience() + experience;

		if (newExperience > MAXIMUM_EXP) {
			newExperience = MAXIMUM_EXP;
		}

		int newCurrentLevel = old.getCurrentLevel();
		int newMaximumLevel = getLevelForExperience(newExperience);

		int delta = newMaximumLevel - old.getMaximumLevel();
		if (delta > 0) {
			newCurrentLevel += delta;
		}

		setSkill(id, new Skill(newExperience, newCurrentLevel, newMaximumLevel));

		if (delta > 0) {
			// here so it gets updated skill
			notifyLevelledUp(id);
		}
	}

	/**
	 * Gets the total level for this skill set.
	 * @return The total level.
	 */
	public int getTotalLevel() {
		int total = 0;
		for(int i = 0; i < skills.length; i++) {
			total += skills[i].getMaximumLevel();
		}
		return total;
	}

	/**
	 * Gets the combat level for this skill set.
	 * @return The combat level.
	 */
	public int getCombatLevel() {
		int attack = skills[Skill.ATTACK].getMaximumLevel();
		int defence = skills[Skill.DEFENCE].getMaximumLevel();
		int strength = skills[Skill.STRENGTH].getMaximumLevel();
		int hitpoints = skills[Skill.HITPOINTS].getMaximumLevel();
		int prayer = skills[Skill.PRAYER].getMaximumLevel();
		int ranged = skills[Skill.RANGED].getMaximumLevel();
		int magic = skills[Skill.MAGIC].getMaximumLevel();

		// base: a quarter of Defence, Hitpoints and half of Prayer (rounded down)
		double base = 0.25 * (defence + hitpoints + prayer / 2);

		// plus the best of melee, ranged and magic; ranged and magic count
		// one and a half times their level, rounded down
		double melee = 0.325 * (attack + strength);
		double ranger = 0.325 * (ranged * 3 / 2);
		double mage = 0.325 * (magic * 3 / 2);

		// rounded down only at the end
		return (int) (base + Math.max(melee, Math.max(ranger, mage)));
	}

	/**
	 * Gets the minimum experience required for the specified level.
	 * @param level The level, from 1 to {@link #MAXIMUM_LEVEL}.
	 * @return The minimum experience.
	 */
	public static double getExperienceForLevel(int level) {
		return EXPERIENCE[level];
	}

	/**
	 * Gets the level reached with the specified experience.
	 * @param experience The experience.
	 * @return The level, from 1 to {@link #MAXIMUM_LEVEL}.
	 */
	public static int getLevelForExperience(double experience) {
		int level = 1;
		while (level < MAXIMUM_LEVEL && experience >= EXPERIENCE[level + 1]) {
			level++;
		}
		return level;
	}

	/**
	 * Normalizes the skills in this set: moves each a level back towards what
	 * its experience is worth. Hitpoints heal, boosts wear off and drained
	 * skills recover. Prayer points only come back by praying at an altar, so
	 * they are left alone.
	 */
	public void normalize() {
		for (int id = 0; id < skills.length; id++) {
			if (id != Skill.PRAYER) {
				recover(id, Integer.compare(skills[id].getMaximumLevel(), skills[id].getCurrentLevel()));
			}
		}
	}

	/**
	 * Gives the skills that recover rapidly the extra turn that makes it so:
	 * those that are drained move a level up. Boosts wear off at the usual
	 * rate.
	 */
	public void normalizeRapid() {
		for (int id = 0; id < skills.length; id++) {
			if (rapidRecovery[id] && id != Skill.PRAYER && skills[id].getCurrentLevel() < skills[id].getMaximumLevel()) {
				recover(id, 1);
			}
		}
	}

	/**
	 * Moves a skill's current level.
	 * @param id The id.
	 * @param step How many levels to move it by.
	 */
	private void recover(int id, int step) {
		if (step != 0) {
			Skill skill = skills[id];
			setSkill(id, new Skill(skill.getExperience(), skill.getCurrentLevel() + step, skill.getMaximumLevel()));
		}
	}

	/**
	 * Sets whether a skill recovers rapidly: twice as fast, whilst it is
	 * drained. No skill does unless content (a prayer) says so.
	 * @param id The id.
	 * @param rapid Whether it does.
	 * @throws IndexOutOfBoundsException if the id is out of bounds.
	 */
	public void setRapidRecovery(int id, boolean rapid) {
		checkBounds(id);
		rapidRecovery[id] = rapid;
	}

	/**
	 * Sets a skill.
	 * @param id The id.
	 * @param skill The skill.
	 * @throws IndexOutOfBoundsException if the id is out of bounds.
	 */
	public void setSkill(int id, Skill skill) {
		checkBounds(id);
		skills[id] = skill;
		notifySkillUpdated(id);
	}

	/**
	 * Checks the bounds of the id.
	 * @param id The id.
	 * @throws IndexOutOfBoundsException if the id is out of bounds.
	 */
	private void checkBounds(int id) {
		if (id < 0 || id >= skills.length) {
			throw new IndexOutOfBoundsException();
		}
	}

	/**
	 * Notifies listeners that a skill has been levelled up.
	 * @param id The skill's id.
	 * @throws IndexOutOfBoundsException if the id is out of bounds.
	 */
	private void notifyLevelledUp(int id) {
		checkBounds(id);
		notifyListeners(listener -> listener.levelledUp(this, id, skills[id]));
	}

	/**
	 * Notifies listeners that a skill has been updated.
	 * @param id The skill's id.
	 * @throws IndexOutOfBoundsException if the id is out of bounds.
	 */
	private void notifySkillUpdated(int id) {
		checkBounds(id);
		notifyListeners(listener -> listener.skillUpdated(this, id, skills[id]));
	}

	/**
	 * Notifies listeners that the skills in this listener have been updated.
	 */
	private void notifySkillsUpdated() {
		notifyListeners(listener -> listener.skillsUpdated(this));
	}

	/**
	 * Notifies listeners, if events are being fired. One that fails is logged
	 * and goes no further: the skill has changed whatever a listener does.
	 * @param notification Notifies a listener.
	 */
	private void notifyListeners(Consumer<SkillListener> notification) {
		if (firingEvents) {
			for (SkillListener listener : listeners) {
				try {
					notification.accept(listener);
				} catch (Throwable t) {
					logger.log(Level.SEVERE, "Error in skill listener " + listener.getClass().getName() + ".", t);
				}
			}
		}
	}

	/**
	 * Stops events from being fired.
	 */
	public void stopFiringEvents() {
		firingEvents = false;
	}

	/**
	 * Re-enables the firing of events.
	 */
	public void startFiringEvents() {
		firingEvents = true;
	}

	/**
	 * Forces this skill set to refresh.
	 */
	public void forceRefresh() {
		notifySkillsUpdated();
	}

	/**
	 * Adds a listener.
	 * @param listener The listener to add.
	 */
	public void addListener(SkillListener listener) {
		listeners.add(listener);
	}

	/**
	 * Removes a listener.
	 * @param listener The listener to remove.
	 */
	public void removeListener(SkillListener listener) {
		listeners.remove(listener);
	}

	/**
	 * Removes all the listeners.
	 */
	public void removeAllListeners() {
		listeners.clear();
	}

}
