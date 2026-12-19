package org.apollo.game.model;

import org.apollo.game.event.impl.ConfigEvent;
import org.apollo.game.event.impl.UpdateRunEnergyEvent;

/**
 * A player's run energy and the run button on the player controls tab.
 * <p>
 * Energy is kept in hundredths of a percent, from 0 to {@link #MAXIMUM}. Each
 * tick a player runs (moves two tiles) costs {@link #drain(double)}, which
 * grows with the weight they carry, up to {@link #HEAVIEST} kilograms. Each
 * tick they do not, it comes back by {@link #restore(int)}, which grows with
 * their Agility level. When it runs out, the run button switches itself off.
 * <p>
 * A player runs when the run button is on, or when they ctrl-click to run a
 * single path, as long as they have energy and running is not
 * {@linkplain #disable(int) disabled}. Disabling running switches the button
 * off, sets the client's button back to walk if it is clicked, and refuses
 * ctrl-click running too, until it wears off.
 * <p>
 * Energy and the button are kept in attributes saved with the player.
 * Disabling is not saved: it is short enough to be over by the time a player
 * logs back in.
 */
public final class RunEnergy {

	/**
	 * Full energy, in hundredths of a percent.
	 */
	public static final int MAXIMUM = 10_000;

	/**
	 * The weight, in kilograms, past which carrying more drains no faster.
	 */
	public static final int HEAVIEST = 64;

	/**
	 * The client config of the run button: 0 to walk, 1 to run.
	 */
	public static final int RUN_CONFIG = 173;

	/**
	 * The attribute keeping the energy.
	 */
	public static final String ENERGY_ATTRIBUTE = "run.energy";

	/**
	 * The attribute keeping whether the run button is on.
	 */
	public static final String ENABLED_ATTRIBUTE = "run.enabled";

	/**
	 * The message when the run button is clicked without the energy to run.
	 */
	public static final String NO_ENERGY_MESSAGE = "You don't have enough energy left to run!";

	/**
	 * The message when the run button is clicked whilst running is disabled.
	 */
	public static final String DISABLED_MESSAGE = "You can't run right now.";

	static {
		SavedAttributes.register(ENERGY_ATTRIBUTE);
		SavedAttributes.register(ENABLED_ATTRIBUTE);
	}

	/**
	 * Gets the energy a tick of running costs.
	 * @param weight The weight carried and worn, in kilograms.
	 * @return The energy, in hundredths of a percent.
	 */
	public static int drain(double weight) {
		int kilograms = (int) Math.floor(Math.max(0, Math.min(HEAVIEST, weight)));
		return 67 + 67 * kilograms / HEAVIEST;
	}

	/**
	 * Gets the energy a tick without running gives back.
	 * @param agility The player's current Agility level.
	 * @return The energy, in hundredths of a percent.
	 */
	public static int restore(int agility) {
		return 8 + Math.max(0, agility) / 6;
	}

	/**
	 * The player.
	 */
	private final Player player;

	/**
	 * The first tick on which the player may run again.
	 */
	private long disabledUntil;

	/**
	 * The energy last shown to the client, in percent, or -1 for none.
	 */
	private int shownPercent = -1;

	/**
	 * Creates the run energy of a player.
	 * @param player The player.
	 */
	RunEnergy(Player player) {
		this.player = player;
	}

	/**
	 * Gets the energy.
	 * @return The energy, in hundredths of a percent.
	 */
	public int getEnergy() {
		Object energy = player.getAttribute(ENERGY_ATTRIBUTE);
		return energy instanceof Number number ? number.intValue() : MAXIMUM;
	}

	/**
	 * Gets the energy as the client shows it.
	 * @return The energy, in whole percent, rounded down.
	 */
	public int getPercent() {
		return getEnergy() / 100;
	}

	/**
	 * Sets the energy, which is kept between 0 and {@link #MAXIMUM}. The run
	 * button switches off if none is left.
	 * @param energy The energy, in hundredths of a percent.
	 */
	public void setEnergy(int energy) {
		energy = Math.max(0, Math.min(MAXIMUM, energy));
		player.setAttribute(ENERGY_ATTRIBUTE, energy);

		int percent = energy / 100;
		if (percent != shownPercent) {
			shownPercent = percent;
			player.send(new UpdateRunEnergyEvent(percent));
		}
		if (energy == 0 && isEnabled()) {
			setEnabled(false);
		}
	}

	/**
	 * Gets whether the run button is on.
	 * @return {@code true} if it is.
	 */
	public boolean isEnabled() {
		return Boolean.TRUE.equals(player.getAttribute(ENABLED_ATTRIBUTE));
	}

	/**
	 * Switches the run button on or off, and shows the client the result. It
	 * does not switch on whilst running is disabled or there is under 1% of
	 * energy left; the player is told why.
	 * @param enabled {@code true} to run, {@code false} to walk.
	 * @return {@code true} if the button is now as asked.
	 */
	public boolean setEnabled(boolean enabled) {
		boolean accepted = true;
		if (enabled && isDisabled()) {
			player.sendMessage(DISABLED_MESSAGE);
			accepted = false;
		} else if (enabled && getPercent() < 1) {
			player.sendMessage(NO_ENERGY_MESSAGE);
			accepted = false;
		}

		boolean running = enabled && accepted;
		player.setAttribute(ENABLED_ATTRIBUTE, running);
		player.send(new ConfigEvent(RUN_CONFIG, running ? 1 : 0));
		return accepted;
	}

	/**
	 * Stops the player running for a number of ticks, starting with this
	 * one: the run button switches off and cannot be switched back on, and
	 * ctrl-click running is ignored, until they are over. Disabling it again
	 * before then only ever makes it last longer.
	 * @param ticks The number of ticks.
	 */
	public void disable(int ticks) {
		disabledUntil = Math.max(disabledUntil, World.getWorld().getTick() + ticks);
		player.setAttribute(ENABLED_ATTRIBUTE, false);
		player.send(new ConfigEvent(RUN_CONFIG, 0));
	}

	/**
	 * Gets whether running is disabled.
	 * @return {@code true} if it is.
	 */
	public boolean isDisabled() {
		return getDisabledTicks() > 0;
	}

	/**
	 * Gets how long running stays disabled.
	 * @return The number of ticks, or 0 if it is not.
	 */
	public long getDisabledTicks() {
		return Math.max(0, disabledUntil - World.getWorld().getTick());
	}

	/**
	 * Sends the client the energy and the run button, as they are now.
	 */
	public void refresh() {
		shownPercent = -1;
		setEnergy(getEnergy());
		player.send(new ConfigEvent(RUN_CONFIG, isEnabled() ? 1 : 0));
	}

	/**
	 * Gets whether the player may take a second step this tick.
	 * @param runningPath {@code true} if the path being walked was
	 * ctrl-clicked to run.
	 * @return {@code true} if they may run.
	 */
	boolean mayRun(boolean runningPath) {
		return (runningPath || isEnabled()) && !isDisabled() && getEnergy() > 0;
	}

	/**
	 * Drains or restores energy, once a tick, after the player has moved.
	 * @param ran {@code true} if the player ran this tick.
	 */
	void pulse(boolean ran) {
		int energy = getEnergy();
		if (ran) {
			setEnergy(energy - drain(player.getWeight()));
		} else if (energy < MAXIMUM) {
			setEnergy(energy + restore(player.getSkillSet().getSkill(Skill.AGILITY).getCurrentLevel()));
		}
	}

}
