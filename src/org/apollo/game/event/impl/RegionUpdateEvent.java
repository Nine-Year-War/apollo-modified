package org.apollo.game.event.impl;

import java.util.List;

import org.apollo.game.event.Event;
import org.apollo.game.model.Position;

/**
 * An event telling a client what has changed in one region (an 8 by 8 zone)
 * of the map it has loaded: items put on the ground, taken from it, or whose
 * amount changed. The 317 client reads it as one zone update packet holding
 * the operations in order.
 */
public final class RegionUpdateEvent extends Event {

	/**
	 * An operation on a region.
	 */
	public sealed interface Operation permits AddGroundItem, RemoveGroundItem, UpdateGroundItem {

		/**
		 * Gets the x coordinate of the tile it acts on.
		 * @return The x coordinate.
		 */
		int x();

		/**
		 * Gets the y coordinate of the tile it acts on.
		 * @return The y coordinate.
		 */
		int y();

	}

	/**
	 * Puts an item on a tile.
	 * @param id The item's id.
	 * @param amount The amount shown.
	 * @param x The tile's x coordinate.
	 * @param y The tile's y coordinate.
	 */
	public record AddGroundItem(int id, int amount, int x, int y) implements Operation {
	}

	/**
	 * Takes an item off a tile: the client takes the first with the id.
	 * @param id The item's id.
	 * @param x The tile's x coordinate.
	 * @param y The tile's y coordinate.
	 */
	public record RemoveGroundItem(int id, int x, int y) implements Operation {
	}

	/**
	 * Changes the amount of an item on a tile: the client changes the first
	 * with the id and the old amount.
	 * @param id The item's id.
	 * @param x The tile's x coordinate.
	 * @param y The tile's y coordinate.
	 * @param oldAmount The amount shown before.
	 * @param newAmount The amount shown now.
	 */
	public record UpdateGroundItem(int id, int x, int y, int oldAmount, int newAmount) implements Operation {
	}

	/**
	 * The position the client's loaded map is built around (the player's
	 * last known region).
	 */
	private final Position base;

	/**
	 * The south-west tile of the region, on the plane the operations act on.
	 */
	private final Position region;

	/**
	 * The operations, in order.
	 */
	private final List<Operation> operations;

	/**
	 * Creates the region update event.
	 * @param base The position the client's loaded map is built around.
	 * @param region The south-west tile of the region.
	 * @param operations The operations, in order, on tiles of the region.
	 */
	public RegionUpdateEvent(Position base, Position region, List<Operation> operations) {
		this.base = base;
		this.region = region;
		this.operations = List.copyOf(operations);
	}

	/**
	 * Gets the position the client's loaded map is built around.
	 * @return The position.
	 */
	public Position getBase() {
		return base;
	}

	/**
	 * Gets the south-west tile of the region.
	 * @return The tile.
	 */
	public Position getRegion() {
		return region;
	}

	/**
	 * Gets the operations, in order.
	 * @return The operations.
	 */
	public List<Operation> getOperations() {
		return operations;
	}

}
