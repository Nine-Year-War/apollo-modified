package org.apollo.game.action;

import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.game.model.region.CollisionFlag;
import org.apollo.game.model.region.CollisionMap;
import org.apollo.game.model.region.GroundItem;
import org.apollo.game.model.region.GroundItems;

/**
 * Takes an item from the ground once the player reaches it. The client walks
 * the player there itself: onto the item's tile, or next to it if the tile
 * cannot be walked on (an item on a table). The item is taken on the tick the
 * player arrives, as the walking queue says they will
 * ({@link org.apollo.game.model.WalkingQueue#getNextPosition()}); if they
 * stop short, or the item goes first, nothing is taken.
 * <p>
 * Which pile is taken is decided again when the player arrives: one they can
 * see then, their own first.
 */
public final class PickupItemAction extends Action<Player> {

	/**
	 * The item's id.
	 */
	private final int id;

	/**
	 * The item's tile.
	 */
	private final Position position;

	/**
	 * Creates the action.
	 * @param player The player.
	 * @param id The item's id.
	 * @param position The item's tile.
	 */
	public PickupItemAction(Player player, int id, Position position) {
		super(1, true, player);
		this.id = id;
		this.position = position;
	}

	@Override
	public void execute() {
		Player player = getCharacter();
		GroundItems items = World.getWorld().getGroundItems();
		GroundItem item = items.find(player, id, position);
		if (item == null) {
			stop(); // taken by someone else, or gone
		} else if (reaches(player.getWalkingQueue().getNextPosition())) {
			items.take(player, item);
			stop();
		} else if (player.getWalkingQueue().size() == 0) {
			stop(); // stopped short of it
		}
	}

	/**
	 * Checks if a player standing on a tile can take the item: from its own
	 * tile, or, if that cannot be walked on, from next to it with no wall
	 * between (the client's own test).
	 * @param from The tile.
	 * @return {@code true} if so.
	 */
	private boolean reaches(Position from) {
		if (from.getHeight() != position.getHeight()) {
			return false;
		}
		if (from.equals(position)) {
			return true;
		}
		CollisionMap collision = World.getWorld().getCollisionMap();
		int x = position.getX(), y = position.getY(), plane = position.getHeight();
		return (collision.getFlags(x, y, plane) & CollisionFlag.BLOCKED) != 0
				&& collision.reachedObject(from.getX(), from.getY(), plane, x, y, 1, 1, 0);
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof PickupItemAction action && action.id == id && action.position.equals(position)
				&& action.getCharacter() == getCharacter();
	}

	@Override
	public int hashCode() {
		return id * 31 + position.hashCode();
	}

}
