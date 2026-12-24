package org.apollo.game.scheduling.impl;

import java.util.function.LongSupplier;

import org.apollo.game.model.Player;
import org.apollo.game.model.SkillSet;
import org.apollo.game.scheduling.ScheduledTask;
import org.apollo.util.CharacterRepository;

/**
 * A {@link ScheduledTask} which normalizes the skills of every player:
 * gradually brings them back to their normal value as specified by the
 * experience. Each skill moves a level a minute: Hitpoints heal, boosts wear
 * off and drained skills recover.
 * <p>
 * One task serves everyone. Players have their turns on different ticks, by
 * their index, so with 2000 of them online it sees to 40 a tick rather than
 * all at once.
 * @author Graham
 */
public final class SkillNormalizationTask extends ScheduledTask {

	/**
	 * The number of ticks between a player's turns. Every other turn is for
	 * the skills that recover rapidly only, so the rest move once in 100
	 * ticks: a minute.
	 */
	private static final int TURN_TICKS = 50;

	/**
	 * The players in the world.
	 */
	private final CharacterRepository<Player> players;

	/**
	 * Gives the current tick.
	 */
	private final LongSupplier clock;

	/**
	 * Creates the skill normalization task.
	 * @param players The players in the world.
	 * @param clock Gives the current tick.
	 */
	public SkillNormalizationTask(CharacterRepository<Player> players, LongSupplier clock) {
		super(1, true);
		this.players = players;
		this.clock = clock;
	}

	@Override
	public void execute() {
		long tick = clock.getAsLong();
		boolean rapidOnly = tick / TURN_TICKS % 2 != 0;
		for (int index = (int) (tick % TURN_TICKS); index <= players.capacity(); index += TURN_TICKS) {
			Player player = players.get(index);
			if (player == null || player.isDead()) {
				continue; // the dead do not heal: they respawn
			}
			SkillSet skills = player.getSkillSet();
			if (rapidOnly) {
				skills.normalizeRapid();
			} else {
				skills.normalize();
			}
		}
	}

}
