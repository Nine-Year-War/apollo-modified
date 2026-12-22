package org.apollo.game.model.obj;

import org.apollo.game.model.Position;
import org.apollo.game.model.def.StaticObjectDefinition;

/**
 * An object placed on the map by the cache: a wall, a tree, a door, a table.
 * Objects are kept packed in their {@link org.apollo.game.model.region.Region}
 * (there are over a million); a {@code StaticObject} is made when one is
 * asked for.
 * @param id The object's id.
 * @param position Its position: the tile it stands on (its south-west tile
 *     if it is bigger) and the plane of the players who can use it.
 * @param type Its type.
 * @param rotation Its rotation, 0 to 3 (west, north, east, south for walls).
 * @author Graham
 */
public record StaticObject(int id, Position position, ObjectType type, int rotation) {

	/**
	 * Gets the object's definition.
	 * @return The definition.
	 */
	public StaticObjectDefinition getDefinition() {
		return StaticObjectDefinition.forId(id);
	}

}
