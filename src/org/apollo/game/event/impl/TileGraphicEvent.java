package org.apollo.game.event.impl;

import org.apollo.game.event.Event;
import org.apollo.game.model.Graphic;
import org.apollo.game.model.Position;

/**
 * An event sent to a player's client to play a graphic on a tile, rather than
 * on a character.
 */
public final class TileGraphicEvent extends Event {

	/**
	 * The region the player last loaded.
	 */
	private final Position region;

	/**
	 * The tile.
	 */
	private final Position position;

	/**
	 * The graphic.
	 */
	private final Graphic graphic;

	/**
	 * Creates the event.
	 * @param region The region the player last loaded.
	 * @param position The tile, inside the map that region loads.
	 * @param graphic The graphic.
	 */
	public TileGraphicEvent(Position region, Position position, Graphic graphic) {
		this.region = region;
		this.position = position;
		this.graphic = graphic;
	}

	/**
	 * Gets the region the player last loaded.
	 * @return The region.
	 */
	public Position getRegion() {
		return region;
	}

	/**
	 * Gets the tile.
	 * @return The tile.
	 */
	public Position getPosition() {
		return position;
	}

	/**
	 * Gets the graphic.
	 * @return The graphic.
	 */
	public Graphic getGraphic() {
		return graphic;
	}

}
