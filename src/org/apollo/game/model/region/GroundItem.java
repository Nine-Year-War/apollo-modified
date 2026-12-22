package org.apollo.game.model.region;

import org.apollo.game.model.Player;
import org.apollo.game.model.Position;

/**
 * An item lying on the ground: dropped by a player, left by a fight (ammo),
 * or put there by the world (an item that respawns when taken).
 * <p>
 * An item dropped by a player is theirs alone for a while (only they can see
 * it or take it), then everyone's, then it disappears; one the world puts
 * there is everyone's and stays. The owner is kept as the player's encoded
 * name, not the player, so it outlives their session: they see their items
 * again if they log back in.
 * <p>
 * Only {@link GroundItems} changes a ground item; anyone may read one.
 */
public final class GroundItem {

	/**
	 * A tick that never comes: an item that never becomes public, or never
	 * disappears.
	 */
	static final long NEVER = Long.MAX_VALUE;

	/**
	 * The owner of an item nobody owns.
	 */
	public static final long NO_OWNER = 0;

	/**
	 * Where an item is in its life.
	 */
	enum State {

		/**
		 * Waiting to be put on the ground (a world item respawning).
		 */
		WAITING,

		/**
		 * On the ground.
		 */
		PLACED,

		/**
		 * Taken, or gone: never on the ground again.
		 */
		REMOVED

	}

	/**
	 * The item's id.
	 */
	private final int id;

	/**
	 * The tile it lies on.
	 */
	private final Position position;

	/**
	 * The encoded name of the player it belongs to, or {@link #NO_OWNER}.
	 */
	private final long owner;

	/**
	 * The ticks a world item takes to come back once taken, or 0 if it does
	 * not.
	 */
	private final int respawnTicks;

	/**
	 * The amount (more than 1 only for items that stack).
	 */
	private int amount;

	/**
	 * Whether everyone can see it.
	 */
	private boolean visibleToAll;

	/**
	 * The tick it becomes everyone's, or {@link #NEVER}.
	 */
	private long revealTick = NEVER;

	/**
	 * The tick it disappears, or {@link #NEVER}.
	 */
	private long expireTick = NEVER;

	/**
	 * The tick its timer is queued for, or -1: a timer that no longer
	 * matches is ignored when its tick comes.
	 */
	private long timerTick = -1;

	/**
	 * Where it is in its life.
	 */
	private State state = State.WAITING;

	/**
	 * Creates a ground item.
	 * @param id The item's id.
	 * @param amount The amount, at least 1.
	 * @param position The tile.
	 * @param owner The owner's encoded name, or {@link #NO_OWNER}.
	 * @param respawnTicks The ticks a world item takes to come back once
	 *     taken, 0 if it does not.
	 */
	GroundItem(int id, int amount, Position position, long owner, int respawnTicks) {
		if (amount < 1) {
			throw new IllegalArgumentException("a ground item's amount must be at least 1, not " + amount);
		}
		this.id = id;
		this.amount = amount;
		this.position = position;
		this.owner = owner;
		this.respawnTicks = respawnTicks;
		this.visibleToAll = owner == NO_OWNER;
	}

	/**
	 * Gets the item's id.
	 * @return The id.
	 */
	public int getId() {
		return id;
	}

	/**
	 * Gets the amount.
	 * @return The amount.
	 */
	public int getAmount() {
		return amount;
	}

	/**
	 * Gets the tile it lies on.
	 * @return The position.
	 */
	public Position getPosition() {
		return position;
	}

	/**
	 * Gets the encoded name of the player it belongs to.
	 * @return The owner, or {@link #NO_OWNER}.
	 */
	public long getOwner() {
		return owner;
	}

	/**
	 * Checks if everyone can see it.
	 * @return {@code true} if so, {@code false} if only its owner can.
	 */
	public boolean isPublic() {
		return visibleToAll;
	}

	/**
	 * Checks if it lies on the ground (it has not been taken or gone).
	 * @return {@code true} if so.
	 */
	public boolean isOnGround() {
		return state == State.PLACED;
	}

	/**
	 * Checks if a player can see (and so take) it.
	 * @param player The player.
	 * @return {@code true} if so.
	 */
	public boolean isVisibleTo(Player player) {
		return isVisibleTo(player.getEncodedName());
	}

	/**
	 * Checks if a player can see it, by their encoded name.
	 * @param viewer The player's encoded name.
	 * @return {@code true} if so.
	 */
	boolean isVisibleTo(long viewer) {
		return visibleToAll || owner == viewer;
	}

	/**
	 * Checks if it is a world item, which comes back when taken.
	 * @return {@code true} if so.
	 */
	public boolean respawns() {
		return respawnTicks > 0;
	}

	int getRespawnTicks() {
		return respawnTicks;
	}

	void setAmount(int amount) {
		this.amount = amount;
	}

	void reveal() {
		visibleToAll = true;
		revealTick = NEVER;
	}

	long getRevealTick() {
		return revealTick;
	}

	long getExpireTick() {
		return expireTick;
	}

	/**
	 * Sets when it becomes everyone's and when it disappears.
	 * @param reveal The tick it becomes everyone's, or {@link #NEVER}.
	 * @param expire The tick it disappears, or {@link #NEVER}.
	 */
	void setTimes(long reveal, long expire) {
		revealTick = visibleToAll ? NEVER : reveal;
		expireTick = expire;
	}

	long getTimerTick() {
		return timerTick;
	}

	void setTimerTick(long tick) {
		timerTick = tick;
	}

	State getState() {
		return state;
	}

	void setState(State state) {
		this.state = state;
	}

	@Override
	public String toString() {
		return GroundItem.class.getSimpleName() + " [id=" + id + ", amount=" + amount + ", position=" + position
				+ ", owner=" + owner + ", public=" + visibleToAll + ", state=" + state + "]";
	}

}
