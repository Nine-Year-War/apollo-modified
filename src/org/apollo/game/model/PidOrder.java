package org.apollo.game.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * The order in which players are processed each tick: their PIDs. A player
 * earlier in the order has their packets handled and their action run
 * first, so when two players attack each other on the same tick, the one
 * with the lower PID hits first (and, if the hit kills, the other does not
 * hit at all).
 * <p>
 * So that no player keeps that edge, the order is shuffled (a "PID swap")
 * every {@link #MINIMUM_SWAP_TICKS} to {@link #MAXIMUM_SWAP_TICKS} ticks, at
 * a random point in that range. A player logging in takes a random place.
 * <p>
 * PIDs are not the players' indices, which clients use and which never
 * change while a player is online. The order is only changed on the game
 * thread or under the game lock (registering and unregistering players).
 */
public final class PidOrder {

	/**
	 * The fewest ticks between two PID swaps (60 seconds).
	 */
	public static final int MINIMUM_SWAP_TICKS = 100;

	/**
	 * The most ticks between two PID swaps (90 seconds).
	 */
	public static final int MAXIMUM_SWAP_TICKS = 150;

	/**
	 * The players, in PID order: a player's PID is their index here.
	 */
	private final List<Player> order = new ArrayList<>(WorldConstants.MAXIMUM_PLAYERS);

	/**
	 * The random number generator choosing places and swap times.
	 */
	private final Random random;

	/**
	 * The tick of the next swap.
	 */
	private long nextSwap;

	/**
	 * Creates the PID order.
	 * @param random The random number generator to use.
	 */
	public PidOrder(Random random) {
		this.random = random;
		this.nextSwap = swapInterval();
	}

	/**
	 * Adds a player at a random place in the order.
	 * @param player The player.
	 */
	public void add(Player player) {
		int pid = random.nextInt(order.size() + 1);
		order.add(pid, player);
		renumber(pid);
	}

	/**
	 * Removes a player from the order.
	 * @param player The player.
	 */
	public void remove(Player player) {
		int pid = player.getPid();
		if (pid < 0 || pid >= order.size() || order.get(pid) != player) {
			return;
		}
		order.remove(pid);
		player.setPid(-1);
		renumber(pid);
	}

	/**
	 * Swaps the PIDs if it is time to. Called once a tick, after the tick's
	 * processing, so that every step of a tick uses the same order.
	 * @param tick The current tick.
	 */
	public void pulse(long tick) {
		if (tick >= nextSwap) {
			swap();
			nextSwap = tick + swapInterval();
		}
	}

	/**
	 * Shuffles the order.
	 */
	public void swap() {
		Collections.shuffle(order, random);
		renumber(0);
	}

	/**
	 * Gets the number of players in the order.
	 * @return The number of players.
	 */
	public int size() {
		return order.size();
	}

	/**
	 * Gets the player with a PID.
	 * @param pid The PID, from 0 to {@link #size()} - 1.
	 * @return The player.
	 */
	public Player get(int pid) {
		return order.get(pid);
	}

	/**
	 * Gets the tick of the next swap.
	 * @return The tick.
	 */
	public long getNextSwap() {
		return nextSwap;
	}

	/**
	 * Gives the players from a place in the order onwards their PIDs.
	 * @param from The first place to renumber.
	 */
	private void renumber(int from) {
		for (int pid = from; pid < order.size(); pid++) {
			order.get(pid).setPid(pid);
		}
	}

	/**
	 * Chooses how many ticks to wait for the next swap.
	 * @return The number of ticks.
	 */
	private int swapInterval() {
		return MINIMUM_SWAP_TICKS + random.nextInt(MAXIMUM_SWAP_TICKS - MINIMUM_SWAP_TICKS + 1);
	}

}
