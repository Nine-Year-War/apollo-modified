package org.apollo.game.model.area;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.apollo.game.model.Position;

/**
 * A named part of the map, made of one or more rectangles, and the rules
 * content gives it: properties such as {@code multi} (multi-way combat). What
 * a property means is up to whoever asks for it.
 */
public final class Area {

	/**
	 * A rectangle of tiles on some planes, inclusive of its bounds.
	 * @param minX The westernmost x coordinate.
	 * @param minY The southernmost y coordinate.
	 * @param maxX The easternmost x coordinate.
	 * @param maxY The northernmost y coordinate.
	 * @param minPlane The lowest plane.
	 * @param maxPlane The highest plane.
	 */
	public record Bounds(int minX, int minY, int maxX, int maxY, int minPlane, int maxPlane) {

		/**
		 * Creates a rectangle.
		 * @throws IllegalArgumentException if it is empty or off the map.
		 */
		public Bounds {
			if (minX < 0 || minY < 0 || maxX >= AreaMap.SIZE || maxY >= AreaMap.SIZE || minX > maxX || minY > maxY
					|| minPlane < 0 || maxPlane > 3 || minPlane > maxPlane) {
				throw new IllegalArgumentException("no such rectangle: " + minX + ", " + minY + " to " + maxX + ", "
						+ maxY + ", planes " + minPlane + " to " + maxPlane);
			}
		}

		/**
		 * Creates a rectangle on every plane.
		 * @param minX The westernmost x coordinate.
		 * @param minY The southernmost y coordinate.
		 * @param maxX The easternmost x coordinate.
		 * @param maxY The northernmost y coordinate.
		 */
		public Bounds(int minX, int minY, int maxX, int maxY) {
			this(minX, minY, maxX, maxY, 0, 3);
		}

		/**
		 * Checks if a tile is in this rectangle.
		 * @param position The tile.
		 * @return {@code true} if so.
		 */
		public boolean contains(Position position) {
			int x = position.getX(), y = position.getY(), plane = position.getHeight();
			return x >= minX && x <= maxX && y >= minY && y <= maxY && plane >= minPlane && plane <= maxPlane;
		}

	}

	/**
	 * The area's name.
	 */
	private final String name;

	/**
	 * The rectangles it is made of.
	 */
	private final List<Bounds> bounds;

	/**
	 * Its properties.
	 */
	private final Map<String, Object> properties;

	/**
	 * Creates an area.
	 * @param name The area's name.
	 * @param bounds The rectangles it is made of, which may overlap.
	 * @param properties Its properties, none of them {@code null}.
	 * @throws IllegalArgumentException if it has no rectangles.
	 */
	public Area(String name, List<Bounds> bounds, Map<String, Object> properties) {
		this.name = Objects.requireNonNull(name, "name");
		this.bounds = List.copyOf(bounds);
		this.properties = Map.copyOf(properties);
		if (this.bounds.isEmpty()) {
			throw new IllegalArgumentException("the area " + name + " has no tiles");
		}
	}

	/**
	 * Gets the area's name.
	 * @return The name.
	 */
	public String getName() {
		return name;
	}

	/**
	 * Gets the rectangles the area is made of.
	 * @return The rectangles.
	 */
	public List<Bounds> getBounds() {
		return bounds;
	}

	/**
	 * Gets the area's properties.
	 * @return The properties, by name.
	 */
	public Map<String, Object> getProperties() {
		return properties;
	}

	/**
	 * Checks if a tile is in the area.
	 * @param position The tile.
	 * @return {@code true} if so.
	 */
	public boolean contains(Position position) {
		for (Bounds rectangle : bounds) {
			if (rectangle.contains(position)) {
				return true;
			}
		}
		return false;
	}

	@Override
	public String toString() {
		return Area.class.getSimpleName() + " [name=" + name + ", properties=" + properties + "]";
	}

}
