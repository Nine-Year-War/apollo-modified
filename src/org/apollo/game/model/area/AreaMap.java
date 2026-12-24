package org.apollo.game.model.area;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.game.model.Player;
import org.apollo.game.model.Position;

/**
 * Finds the areas a tile is in, and follows each player from one to the next.
 * <p>
 * Areas may overlap. Where two that do say different things about the same
 * property, the one added last decides, so a single-way arena can be put
 * inside a multi-way part of the Wilderness.
 * <p>
 * Each map square (64 by 64 tiles) lists the rectangles that touch it, so
 * looking a tile up costs the few around it however many areas there are, and
 * nothing in the parts of the world with none. A player is looked up only on
 * a tick they have moved.
 * <p>
 * Use it on the game thread.
 */
public final class AreaMap {

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(AreaMap.class.getName());

	/**
	 * The number of map squares along each axis.
	 */
	private static final int SQUARES = 256;

	/**
	 * The number of tiles along each axis of the world.
	 */
	static final int SIZE = SQUARES * 64;

	/**
	 * A rectangle of an area.
	 * @param area The area.
	 * @param bounds The rectangle.
	 */
	private record Entry(Area area, Area.Bounds bounds) {

	}

	/**
	 * What a map square with no areas has.
	 */
	private static final Entry[] NONE = new Entry[0];

	/**
	 * The rectangles touching each map square, in the order they were added,
	 * or {@code null} where there are none.
	 */
	private final Entry[][] squares = new Entry[SQUARES * SQUARES][];

	/**
	 * The areas, by name.
	 */
	private final Map<String, Area> areas = new LinkedHashMap<>();

	/**
	 * The listeners.
	 */
	private final List<AreaListener> listeners = new CopyOnWriteArrayList<>();

	/**
	 * Whether areas have come or gone since players were last looked up, so
	 * that even those standing still are to be.
	 */
	private boolean changed;

	/**
	 * Adds an area.
	 * @param area The area.
	 * @throws IllegalArgumentException if there is one with its name already.
	 */
	public void add(Area area) {
		if (areas.putIfAbsent(area.getName(), area) != null) {
			throw new IllegalArgumentException("there is already an area named " + area.getName());
		}
		for (Area.Bounds bounds : area.getBounds()) {
			Entry entry = new Entry(area, bounds);
			for (int x = bounds.minX() >> 6; x <= bounds.maxX() >> 6; x++) {
				for (int y = bounds.minY() >> 6; y <= bounds.maxY() >> 6; y++) {
					int square = x * SQUARES + y;
					Entry[] entries = squares[square] == null ? NONE : squares[square];
					entries = Arrays.copyOf(entries, entries.length + 1);
					entries[entries.length - 1] = entry;
					squares[square] = entries;
				}
			}
		}
		changed = true;
	}

	/**
	 * Removes an area. The players in it are told they have left it at the
	 * end of the tick.
	 * @param area The area.
	 * @return {@code true} if it was there.
	 */
	public boolean remove(Area area) {
		if (!areas.remove(area.getName(), area)) {
			return false;
		}
		for (Area.Bounds bounds : area.getBounds()) {
			for (int x = bounds.minX() >> 6; x <= bounds.maxX() >> 6; x++) {
				for (int y = bounds.minY() >> 6; y <= bounds.maxY() >> 6; y++) {
					int square = x * SQUARES + y;
					if (squares[square] != null) {
						Entry[] left = Arrays.stream(squares[square]).filter(entry -> entry.area != area).toArray(Entry[]::new);
						squares[square] = left.length == 0 ? null : left;
					}
				}
			}
		}
		changed = true;
		return true;
	}

	/**
	 * Gets an area by its name.
	 * @param name The name.
	 * @return The area, or {@code null} if there is none.
	 */
	public Area find(String name) {
		return areas.get(name);
	}

	/**
	 * Gets every area.
	 * @return The areas, in the order they were added.
	 */
	public Collection<Area> getAreas() {
		return Collections.unmodifiableCollection(areas.values());
	}

	/**
	 * Gets the areas a tile is in.
	 * @param position The tile.
	 * @return The areas, in the order they were added.
	 */
	public List<Area> at(Position position) {
		List<Area> found = null;
		for (Entry entry : near(position)) {
			if (entry.bounds.contains(position)) {
				if (found == null) {
					found = new ArrayList<>(2);
				} else if (found.contains(entry.area)) {
					continue; // two of its rectangles overlap
				}
				found.add(entry.area);
			}
		}
		return found == null ? List.of() : Collections.unmodifiableList(found);
	}

	/**
	 * Gets a property of a tile: what the last area added there that has the
	 * property says.
	 * @param position The tile.
	 * @param property The property's name.
	 * @return Its value, or {@code null} if no area there has it.
	 */
	public Object get(Position position, String property) {
		Entry[] entries = near(position);
		for (int i = entries.length - 1; i >= 0; i--) {
			Object value = entries[i].area.getProperties().get(property);
			if (value != null && entries[i].bounds.contains(position)) {
				return value;
			}
		}
		return null;
	}

	/**
	 * Checks if a property of a tile is {@code true}.
	 * @param position The tile.
	 * @param property The property's name.
	 * @return {@code true} if so, {@code false} if it is anything else or no
	 * area there has it.
	 */
	public boolean is(Position position, String property) {
		return Boolean.TRUE.equals(get(position, property));
	}

	/**
	 * Gets the rectangles touching a tile's map square.
	 * @param position The tile.
	 * @return The rectangles.
	 */
	private Entry[] near(Position position) {
		int x = position.getX(), y = position.getY();
		if (x < 0 || y < 0 || x >= SIZE || y >= SIZE) {
			return NONE;
		}
		Entry[] entries = squares[(x >> 6) * SQUARES + (y >> 6)];
		return entries == null ? NONE : entries;
	}

	/**
	 * Looks up the players who have moved, and tells the listeners about those
	 * who are in different areas now. Called once a tick, after movement.
	 * @param players The players in the world.
	 */
	public void update(Iterable<Player> players) {
		boolean everyone = changed;
		changed = false;
		for (Player player : players) {
			Position position = player.getPosition();
			// a position is never changed, only replaced: the same one means
			// the player has not moved
			if (everyone || position != player.getAreaPosition()) {
				move(player, at(position), position);
			}
		}
	}

	/**
	 * Takes a player who is leaving the world out of every area they are in.
	 * @param player The player.
	 */
	public void leave(Player player) {
		move(player, List.of(), null);
	}

	/**
	 * Puts a player in areas, telling the listeners if they are not the ones
	 * they were in.
	 * @param player The player.
	 * @param now The areas they are in now.
	 * @param position Where they are.
	 */
	private void move(Player player, List<Area> now, Position position) {
		List<Area> before = player.getAreas();
		player.setAreas(now, position);
		if (before.equals(now)) {
			return;
		}
		List<Area> left = without(before, now), entered = without(now, before);
		for (AreaListener listener : listeners) {
			try {
				listener.areasChanged(player, left, entered);
			} catch (Throwable t) {
				// even an Error: a plugin's mistake must not cost anyone else
				logger.log(Level.SEVERE, "Error in area listener " + listener.getClass().getName() + " for " + player + ".", t);
			}
		}
	}

	/**
	 * Gets the areas in one list that are not in another.
	 * @param areas The list.
	 * @param others The other.
	 * @return The areas.
	 */
	private static List<Area> without(List<Area> areas, List<Area> others) {
		return areas.stream().filter(area -> !others.contains(area)).toList();
	}

	/**
	 * Adds a listener.
	 * @param listener The listener.
	 */
	public void addListener(AreaListener listener) {
		listeners.add(listener);
	}

	/**
	 * Removes a listener.
	 * @param listener The listener.
	 */
	public void removeListener(AreaListener listener) {
		listeners.remove(listener);
	}

}
