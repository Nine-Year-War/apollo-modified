package org.apollo.game.model.region;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.LongSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.game.event.Event;
import org.apollo.game.event.impl.ClearRegionEvent;
import org.apollo.game.event.impl.RegionUpdateEvent;
import org.apollo.game.event.impl.RegionUpdateEvent.AddGroundItem;
import org.apollo.game.event.impl.RegionUpdateEvent.Operation;
import org.apollo.game.event.impl.RegionUpdateEvent.RemoveGroundItem;
import org.apollo.game.event.impl.RegionUpdateEvent.UpdateGroundItem;
import org.apollo.game.model.Inventory;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.def.ItemDefinition;
import org.apollo.game.model.def.UntradeableItems;

/**
 * Every item lying on the ground: putting them there, taking them, their
 * timers, and telling clients about them.
 * <p>
 * <b>Where they are.</b> Each item lies in the {@link Region} (8 by 8 tiles)
 * of its tile, which is also the client's zone: a client has 13 by 13 of them
 * loaded, so what it needs is a handful of region lookups away. Only regions
 * with items hold a list.
 * <p>
 * <b>Their life.</b> A dropped item is its owner's alone for {@link
 * #REVEAL_TICKS} (60 seconds), then everyone's, and disappears {@link
 * #DESPAWN_TICKS} (3 minutes) after it was dropped. One that cannot be traded
 * ({@link UntradeableItems}) stays its owner's alone until it disappears, or
 * dropping it would be a way to trade it. A stackable item dropped
 * where its owner already has a pile of it that only they see joins the pile,
 * which starts its timers again. A world item ({@link #spawn}) is everyone's,
 * stays, and comes back a while after it is taken. Timers wait in one queue
 * by tick, worked through once a tick ({@link #pulse()}): no task per item. A
 * tile holds at most {@link #MAX_PER_TILE} items and a region {@link
 * #MAX_PER_REGION}, which keeps what any client is sent bounded.
 * <p>
 * <b>Never duplicated.</b> Everything happens on the game thread, one thing
 * at a time. A drop checks there is room before the item leaves the
 * inventory, and the item lands where it was checked; a pickup puts the item
 * in the inventory first and then takes from the ground exactly what went in,
 * leaving the rest; an item is marked gone the moment it is, so a second
 * pickup that tick finds nothing.
 * <p>
 * <b>Telling clients.</b> Every change is recorded once, with who can see it
 * (its owner, everyone, or everyone but its owner as it becomes public), in
 * buckets by map square (64 by 64). After each tick's player updates, each
 * player is sent the changes in the regions of their map they can see,
 * grouped into one packet per region ({@link #synchronize}); this runs in the
 * parallel synchronization phase and only reads. The client keeps ground
 * items when its map moves (it shifts them) and when its player changes
 * plane, so when either happens the player's regions that have ever held an
 * item are cleared and sent afresh instead: whatever the client held, it then
 * holds what is there. The changes are forgotten once every player has been
 * sent them ({@link #endTick()}).
 * <p>
 * The client takes an item off a tile by id alone, the first it finds. Where
 * a player can see several piles of the same item on a tile and one goes,
 * that item's piles on the tile are taken and put back as they now are, so
 * the client never shows the wrong one gone.
 */
public final class GroundItems {

	/**
	 * Ticks a dropped item is its owner's alone: 60 seconds.
	 */
	public static final int REVEAL_TICKS = 100;

	/**
	 * Ticks from a drop until the item disappears: 3 minutes.
	 */
	public static final int DESPAWN_TICKS = 300;

	/**
	 * The most items on one tile.
	 */
	public static final int MAX_PER_TILE = 128;

	/**
	 * The most items in one region.
	 */
	public static final int MAX_PER_REGION = 1024;

	/**
	 * Ticks before a world item tries again to come back, if its tile was
	 * full.
	 */
	static final int RESPAWN_RETRY_TICKS = 10;

	/**
	 * The message for a drop where there is no room.
	 */
	public static final String NO_ROOM = "There isn't enough room here to drop that.";

	/**
	 * The regions a client has loaded, along each axis.
	 */
	private static final int REGIONS_IN_VIEW = 13;

	/**
	 * The logger.
	 */
	private static final Logger logger = Logger.getLogger(GroundItems.class.getName());

	/**
	 * What a change did to an item.
	 */
	private enum Kind {
		ADD, REMOVE, COUNT
	}

	/**
	 * Who a change shows to.
	 */
	private enum Audience {
		EVERYONE, OWNER, ALL_BUT_OWNER
	}

	/**
	 * A change to an item on the ground, as it was when it happened.
	 * @param kind What it did.
	 * @param x The tile's x coordinate.
	 * @param y The tile's y coordinate.
	 * @param plane The plane.
	 * @param id The item's id.
	 * @param amount The amount (the new one for a {@link Kind#COUNT}).
	 * @param oldAmount The amount before a {@link Kind#COUNT}.
	 * @param audience Who it shows to.
	 * @param owner The item's owner.
	 */
	private record Change(Kind kind, int x, int y, int plane, int id, int amount, int oldAmount, Audience audience,
			long owner) {

		/**
		 * Checks if a player sees this change.
		 * @param viewer The player's encoded name.
		 * @return {@code true} if so.
		 */
		boolean shownTo(long viewer) {
			return switch (audience) {
				case EVERYONE -> true;
				case OWNER -> viewer == owner;
				case ALL_BUT_OWNER -> viewer != owner;
			};
		}

		/**
		 * Gets the key of the item and tile it acts on, within a region.
		 * @return The key.
		 */
		long pile() {
			return pileKey(id, x, y);
		}

	}

	/**
	 * The regions.
	 */
	private final RegionRepository regions;

	/**
	 * The current tick.
	 */
	private final LongSupplier clock;

	/**
	 * Items waiting for a timer, by the tick it fires on.
	 */
	private final TreeMap<Long, List<GroundItem>> timers = new TreeMap<>();

	/**
	 * The map squares (64 by 64 tiles) along each axis.
	 */
	private static final int SQUARES = 256;

	/**
	 * This tick's changes, by map square ({@link #squareKey}): null for a
	 * square with none. Indexed rather than hashed, as every player looks up
	 * the squares round them every tick.
	 */
	@SuppressWarnings({ "unchecked", "rawtypes" })
	private final List<Change>[] changes = new List[SQUARES * SQUARES];

	/**
	 * The squares with changes this tick.
	 */
	private final List<Integer> changedSquares = new ArrayList<>();

	/**
	 * The number of items on the ground.
	 */
	private int size;

	/**
	 * Creates the ground items of a map.
	 * @param regions The map's regions.
	 * @param clock The current tick.
	 */
	public GroundItems(RegionRepository regions, LongSupplier clock) {
		this.regions = regions;
		this.clock = clock;
	}

	// --- putting items on the ground ------------------------------------------

	/**
	 * Drops an item for a player: theirs alone for a while, then everyone's,
	 * then gone. A stackable item joins a pile of it the player has on the
	 * tile that only they see.
	 * @param owner The player.
	 * @param id The item's id.
	 * @param amount The amount (at least 1; more than 1 only if it stacks).
	 * @param position The tile.
	 * @return The item on the ground, or null if there is no room (or no
	 *     map) there.
	 */
	public GroundItem drop(Player owner, int id, int amount, Position position) {
		return drop(owner.getEncodedName(), id, amount, position);
	}

	/**
	 * Drops an item for a player by their encoded name, or for nobody
	 * ({@link GroundItem#NO_OWNER}): then everyone sees it at once, until it
	 * disappears.
	 * @param owner The owner's encoded name, or {@link GroundItem#NO_OWNER}.
	 * @param id The item's id.
	 * @param amount The amount (at least 1; more than 1 only if it stacks).
	 * @param position The tile.
	 * @return The item on the ground, or null if there is no room (or no
	 *     map) there.
	 */
	public GroundItem drop(long owner, int id, int amount, Position position) {
		checkAmount(id, amount);
		Region region = regions.get(position);
		if (region == null) {
			return null;
		}
		GroundItem pile = pileFor(region, owner, id, amount, position);
		if (pile != null) {
			addToPile(pile, amount);
			return pile;
		}
		if (!hasRoom(region, position)) {
			return null;
		}
		GroundItem item = new GroundItem(id, amount, position, owner, 0);
		startTimes(item);
		place(region, item);
		return item;
	}

	/**
	 * Puts a world item on the ground: everyone's, there until taken, and
	 * back a while after it is.
	 * @param id The item's id.
	 * @param amount The amount (at least 1; more than 1 only if it stacks).
	 * @param position The tile.
	 * @param respawnTicks The ticks it takes to come back once taken, 0 for
	 *     an item that does not come back.
	 * @return The item on the ground, or null if there is no room (or no
	 *     map) there.
	 */
	public GroundItem spawn(int id, int amount, Position position, int respawnTicks) {
		checkAmount(id, amount);
		if (respawnTicks < 0) {
			throw new IllegalArgumentException("respawn ticks must not be negative: " + respawnTicks);
		}
		Region region = regions.get(position);
		if (region == null || !hasRoom(region, position)) {
			return null;
		}
		GroundItem item = new GroundItem(id, amount, position, GroundItem.NO_OWNER, respawnTicks);
		item.setTimes(GroundItem.NEVER, GroundItem.NEVER);
		place(region, item);
		return item;
	}

	/**
	 * Drops the item in a slot of a player's inventory where they stand: the
	 * whole stack, if it is one. Nothing happens if the slot does not hold
	 * the item the client says, and the player is told if there is no room.
	 * @param player The player.
	 * @param slot The inventory slot.
	 * @param id The item's id, as the client sent it.
	 * @return {@code true} if it was dropped.
	 */
	public boolean dropFromInventory(Player player, int slot, int id) {
		Inventory inventory = player.getInventory();
		if (slot < 0 || slot >= inventory.capacity()) {
			return false;
		}
		Item item = inventory.get(slot);
		if (item == null || item.getId() != id || item.getAmount() < 1) {
			return false;
		}

		Position position = player.getPosition();
		Region region = regions.get(position);
		long owner = player.getEncodedName();
		GroundItem pile = region == null ? null : pileFor(region, owner, id, item.getAmount(), position);
		if (region == null || pile == null && !hasRoom(region, position)) {
			player.sendMessage(NO_ROOM);
			return false;
		}

		// the room is there: the item leaves the inventory and lands at once
		inventory.reset(slot);
		if (pile != null) {
			addToPile(pile, item.getAmount());
		} else {
			GroundItem dropped = new GroundItem(id, item.getAmount(), position, owner, 0);
			startTimes(dropped);
			place(region, dropped);
		}
		return true;
	}

	/**
	 * Checks an amount for an item put on the ground.
	 * @param id The item's id.
	 * @param amount The amount.
	 */
	private static void checkAmount(int id, int amount) {
		if (amount < 1) {
			throw new IllegalArgumentException("a ground item's amount must be at least 1, not " + amount);
		}
		if (amount > 1 && !ItemDefinition.isStackable(id)) {
			throw new IllegalArgumentException("item " + id + " does not stack: drop it one at a time");
		}
	}

	/**
	 * Gets the pile a stackable item dropped by an owner joins: one of theirs
	 * on the tile that only they see, with room in its amount.
	 * @param region The tile's region.
	 * @param owner The owner.
	 * @param id The item's id.
	 * @param amount The amount dropped.
	 * @param position The tile.
	 * @return The pile, or null if it makes a new one.
	 */
	private static GroundItem pileFor(Region region, long owner, int id, int amount, Position position) {
		List<GroundItem> items = region.groundItems();
		if (owner == GroundItem.NO_OWNER || items == null || !ItemDefinition.isStackable(id)) {
			return null;
		}
		for (GroundItem item : items) {
			if (item.getId() == id && item.getOwner() == owner && !item.isPublic() && item.getPosition().equals(position)
					&& (long) item.getAmount() + amount <= Integer.MAX_VALUE) {
				return item;
			}
		}
		return null;
	}

	/**
	 * Checks if a tile has room for another item.
	 * @param region The tile's region.
	 * @param position The tile.
	 * @return {@code true} if so.
	 */
	private static boolean hasRoom(Region region, Position position) {
		List<GroundItem> items = region.groundItems();
		if (items == null) {
			return true;
		}
		if (items.size() >= MAX_PER_REGION) {
			return false;
		}
		int onTile = 0;
		for (GroundItem item : items) {
			if (item.getPosition().equals(position)) {
				onTile++;
			}
		}
		return onTile < MAX_PER_TILE;
	}

	/**
	 * Puts an item on the ground and starts its timers.
	 * @param region Its region.
	 * @param item The item.
	 */
	private void place(Region region, GroundItem item) {
		region.addGroundItem(item);
		item.setState(GroundItem.State.PLACED);
		size++;
		record(Kind.ADD, item, item.getAmount(), 0, audienceOf(item));
		scheduleNext(item);
	}

	/**
	 * Adds to a pile, which starts its timers again.
	 * @param pile The pile.
	 * @param amount The amount added.
	 */
	private void addToPile(GroundItem pile, int amount) {
		setAmount(pile, pile.getAmount() + amount);
		startTimes(pile);
		scheduleNext(pile);
	}

	/**
	 * Sets a dropped item's times from now: when it becomes everyone's (never,
	 * if it cannot be traded) and when it disappears.
	 * @param item The item.
	 */
	private void startTimes(GroundItem item) {
		long now = clock.getAsLong();
		long reveal = UntradeableItems.contains(item.getId()) ? GroundItem.NEVER : now + REVEAL_TICKS;
		item.setTimes(reveal, now + DESPAWN_TICKS);
	}

	// --- finding and taking items -----------------------------------------------

	/**
	 * Gets the items on a tile, oldest first.
	 * @param position The tile.
	 * @return The items.
	 */
	public List<GroundItem> getItems(Position position) {
		Region region = regions.get(position);
		List<GroundItem> items = region == null ? null : region.groundItems();
		if (items == null) {
			return List.of();
		}
		List<GroundItem> onTile = new ArrayList<>();
		for (GroundItem item : items) {
			if (item.getPosition().equals(position)) {
				onTile.add(item);
			}
		}
		return onTile;
	}

	/**
	 * Gets the item a player means by an item on a tile: one they can see,
	 * their own if they have one there, otherwise the oldest.
	 * @param player The player.
	 * @param id The item's id.
	 * @param position The tile.
	 * @return The item, or null if they can see none.
	 */
	public GroundItem find(Player player, int id, Position position) {
		Region region = regions.get(position);
		List<GroundItem> items = region == null ? null : region.groundItems();
		if (items == null) {
			return null;
		}
		long viewer = player.getEncodedName();
		GroundItem found = null;
		for (GroundItem item : items) {
			if (item.getId() == id && item.getPosition().equals(position) && item.isVisibleTo(viewer)) {
				if (item.getOwner() == viewer) {
					return item;
				}
				if (found == null) {
					found = item;
				}
			}
		}
		return found;
	}

	/**
	 * Puts as much of an item as fits into a player's inventory, and takes
	 * that much off the ground: the rest stays. A player who cannot see the
	 * item, or an item already gone, gives nothing.
	 * @param player The player.
	 * @param item The item.
	 * @return The amount taken.
	 */
	public int take(Player player, GroundItem item) {
		if (!item.isOnGround() || !item.isVisibleTo(player)) {
			return 0;
		}
		int amount = item.getAmount();
		Item rest = player.getInventory().add(new Item(item.getId(), amount));
		int left = rest == null ? 0 : rest.getAmount();
		int taken = amount - left;
		if (taken <= 0) {
			return 0; // no room: the inventory has told the player
		}
		if (left == 0) {
			remove(item);
		} else {
			setAmount(item, left);
		}
		return taken;
	}

	/**
	 * Takes an item off the ground for good (a world item comes back later).
	 * @param item The item.
	 * @return {@code true} if it was on the ground.
	 */
	public boolean remove(GroundItem item) {
		if (!item.isOnGround()) {
			return false;
		}
		// gone at once, whatever follows, so it can never be taken twice
		item.setState(GroundItem.State.REMOVED);
		item.setTimerTick(-1);
		Region region = regions.get(item.getPosition());
		if (region == null || !region.removeGroundItem(item)) {
			return false; // its map has gone (tests clear the map)
		}
		size--;
		record(Kind.REMOVE, item, item.getAmount(), 0, audienceOf(item));
		if (item.respawns()) {
			GroundItem next = new GroundItem(item.getId(), item.getAmount(), item.getPosition(), GroundItem.NO_OWNER,
					item.getRespawnTicks());
			next.setTimes(GroundItem.NEVER, GroundItem.NEVER);
			schedule(next, clock.getAsLong() + item.getRespawnTicks());
		}
		return true;
	}

	/**
	 * Changes the amount of an item on the ground.
	 * @param item The item.
	 * @param amount The new amount, at least 1.
	 */
	private void setAmount(GroundItem item, int amount) {
		int old = item.getAmount();
		item.setAmount(amount);
		record(Kind.COUNT, item, amount, old, audienceOf(item));
	}

	/**
	 * Gets the number of items on the ground.
	 * @return The number.
	 */
	public int size() {
		return size;
	}

	// --- timers -------------------------------------------------------------------

	/**
	 * Fires the timers due by now: items becoming everyone's, disappearing,
	 * or coming back. Called once a tick by the world, before scheduled tasks.
	 */
	public void pulse() {
		long now = clock.getAsLong();
		Map.Entry<Long, List<GroundItem>> due;
		while ((due = timers.firstEntry()) != null && due.getKey() <= now) {
			timers.pollFirstEntry();
			long tick = due.getKey();
			for (GroundItem item : due.getValue()) {
				if (item.getTimerTick() != tick) {
					continue; // its timer has moved, or it has gone
				}
				item.setTimerTick(-1);
				try {
					fire(item, now);
				} catch (Throwable t) { // even an Error: the other items' timers are due too
					logger.log(Level.SEVERE, "A ground item's timer failed: " + item + ".", t);
				}
			}
		}
	}

	/**
	 * Fires an item's timer.
	 * @param item The item.
	 * @param now The current tick.
	 */
	private void fire(GroundItem item, long now) {
		switch (item.getState()) {
			case WAITING -> {
				Region region = regions.get(item.getPosition());
				if (region == null) {
					item.setState(GroundItem.State.REMOVED); // its map has gone
				} else if (hasRoom(region, item.getPosition())) {
					place(region, item);
				} else {
					schedule(item, now + RESPAWN_RETRY_TICKS);
				}
			}
			case PLACED -> {
				if (!item.isPublic() && now >= item.getRevealTick()) {
					item.reveal();
					record(Kind.ADD, item, item.getAmount(), 0, Audience.ALL_BUT_OWNER);
					scheduleNext(item);
				} else if (now >= item.getExpireTick()) {
					remove(item);
				} else {
					scheduleNext(item);
				}
			}
			case REMOVED -> {
				// gone already
			}
		}
	}

	/**
	 * Queues an item for its next timer, if it has one.
	 * @param item The item.
	 */
	private void scheduleNext(GroundItem item) {
		long next = Math.min(item.getRevealTick(), item.getExpireTick());
		if (next == GroundItem.NEVER) {
			item.setTimerTick(-1);
		} else {
			schedule(item, next);
		}
	}

	/**
	 * Queues an item's timer for a tick (the next one at the soonest). A timer
	 * queued before for it no longer counts.
	 * @param item The item.
	 * @param tick The tick.
	 */
	private void schedule(GroundItem item, long tick) {
		long at = Math.max(tick, clock.getAsLong() + 1);
		item.setTimerTick(at);
		timers.computeIfAbsent(at, key -> new ArrayList<>()).add(item);
	}

	// --- telling clients ------------------------------------------------------

	/**
	 * Gets who sees an item as it is now.
	 * @param item The item.
	 * @return Everyone if it is public, its owner if not.
	 */
	private static Audience audienceOf(GroundItem item) {
		return item.isPublic() ? Audience.EVERYONE : Audience.OWNER;
	}

	/**
	 * Records a change, for the players who can see it to be sent it.
	 * @param kind What it did.
	 * @param item The item.
	 * @param amount The amount (the new one for a count).
	 * @param oldAmount The amount before a count.
	 * @param audience Who it shows to.
	 */
	private void record(Kind kind, GroundItem item, int amount, int oldAmount, Audience audience) {
		Position position = item.getPosition();
		Change change = new Change(kind, position.getX(), position.getY(), position.getHeight(), item.getId(), amount,
				oldAmount, audience, item.getOwner());
		int key = squareKey(change.x(), change.y());
		List<Change> square = changes[key];
		if (square == null) {
			square = changes[key] = new ArrayList<>();
			changedSquares.add(key);
		}
		square.add(change);
	}

	/**
	 * Sends a player what their client needs to show the ground items it
	 * should: everything in their regions when their map has moved or they
	 * have changed plane, otherwise this tick's changes they can see. Called
	 * for each player after their update each tick, in parallel: it only
	 * reads the ground items.
	 * @param player The player.
	 */
	public void synchronize(Player player) {
		for (Event event : events(player)) {
			player.send(event);
		}
	}

	/**
	 * Works out what a player's client needs (see {@link #synchronize}), and
	 * notes which plane it was sent.
	 * @param player The player.
	 * @return The events, in order.
	 */
	List<Event> events(Player player) {
		Position base = player.getLastKnownRegion();
		if (base == null) {
			return List.of();
		}
		int plane = player.getPosition().getHeight();
		int sentPlane = player.getGroundItemPlane();
		if (player.hasRegionChanged() || plane != sentPlane) {
			player.setGroundItemPlane(plane);
			// a client that has had none since it logged in holds none
			return everything(player.getEncodedName(), base, plane, sentPlane != Player.NO_GROUND_ITEM_PLANE);
		}
		return changedSquares.isEmpty() ? List.of() : changes(player.getEncodedName(), base, plane);
	}

	/**
	 * Gets everything in a player's regions that they can see on a plane,
	 * each region cleared first if the client may hold items there.
	 * @param viewer The player's encoded name.
	 * @param base The position their map is built around.
	 * @param plane The plane.
	 * @param clear Whether to clear the regions first.
	 * @return The events.
	 */
	private List<Event> everything(long viewer, Position base, int plane, boolean clear) {
		List<Event> events = new ArrayList<>();
		int firstX = base.getTopLeftRegionX(), firstY = base.getTopLeftRegionY();
		for (int regionX = firstX; regionX < firstX + REGIONS_IN_VIEW; regionX++) {
			for (int regionY = firstY; regionY < firstY + REGIONS_IN_VIEW; regionY++) {
				Region region = regions.get(regionX * Region.REGION_SIZE, regionY * Region.REGION_SIZE);
				if (region == null || !region.hadGroundItems()) {
					continue; // no client can hold an item here
				}
				Position corner = new Position(regionX * Region.REGION_SIZE, regionY * Region.REGION_SIZE, plane);
				if (clear) {
					events.add(new ClearRegionEvent(base, corner));
				}
				List<GroundItem> items = region.groundItems();
				if (items == null) {
					continue;
				}
				List<Operation> operations = new ArrayList<>();
				for (GroundItem item : items) {
					Position position = item.getPosition();
					if (position.getHeight() == plane && item.isVisibleTo(viewer)) {
						operations.add(new AddGroundItem(item.getId(), item.getAmount(), position.getX(), position.getY()));
					}
				}
				if (!operations.isEmpty()) {
					events.add(new RegionUpdateEvent(base, corner, operations));
				}
			}
		}
		return events;
	}

	/**
	 * Gets this tick's changes in a player's regions on a plane that they
	 * can see, one event per region.
	 * @param viewer The player's encoded name.
	 * @param base The position their map is built around.
	 * @param plane The plane.
	 * @return The events.
	 */
	private List<Event> changes(long viewer, Position base, int plane) {
		int minX = base.getTopLeftRegionX() * Region.REGION_SIZE, minY = base.getTopLeftRegionY() * Region.REGION_SIZE;
		int maxX = minX + REGIONS_IN_VIEW * Region.REGION_SIZE, maxY = minY + REGIONS_IN_VIEW * Region.REGION_SIZE;
		Map<Integer, List<Change>> byRegion = null;
		for (int squareX = Math.max(0, minX >> 6); squareX <= Math.min(SQUARES - 1, maxX - 1 >> 6); squareX++) {
			for (int squareY = Math.max(0, minY >> 6); squareY <= Math.min(SQUARES - 1, maxY - 1 >> 6); squareY++) {
				List<Change> square = changes[squareX << 8 | squareY];
				if (square == null) {
					continue;
				}
				for (Change change : square) {
					if (change.plane() == plane && change.x() >= minX && change.x() < maxX && change.y() >= minY
							&& change.y() < maxY && change.shownTo(viewer)) {
						if (byRegion == null) {
							byRegion = new LinkedHashMap<>();
						}
						byRegion.computeIfAbsent(change.x() >> 3 << 16 | change.y() >> 3, key -> new ArrayList<>())
								.add(change);
					}
				}
			}
		}
		if (byRegion == null) {
			return List.of();
		}
		List<Event> events = new ArrayList<>(byRegion.size());
		for (List<Change> seen : byRegion.values()) {
			Change first = seen.get(0);
			Position corner = new Position(first.x() & ~7, first.y() & ~7, plane);
			List<Operation> operations = operations(viewer, seen);
			if (!operations.isEmpty()) {
				events.add(new RegionUpdateEvent(base, corner, operations));
			}
		}
		return events;
	}

	/**
	 * Turns the changes a player saw in one region this tick into operations
	 * for their client. Changes to an item on a tile that lost one of its
	 * piles are not sent one by one: that item's piles on the tile are taken
	 * off and put back as they now are, since the client takes off the first
	 * pile with the id, which may not be the one that went.
	 * @param viewer The player's encoded name.
	 * @param seen The changes, in order.
	 * @return The operations.
	 */
	private List<Operation> operations(long viewer, List<Change> seen) {
		Map<Long, int[]> rebuilt = null; // pile key -> {added, removed}
		for (Change change : seen) {
			if (change.kind() == Kind.REMOVE) {
				if (rebuilt == null) {
					rebuilt = new HashMap<>();
				}
				rebuilt.put(change.pile(), new int[2]);
			}
		}
		if (rebuilt != null) {
			for (Change change : seen) {
				int[] counts = rebuilt.get(change.pile());
				if (counts != null && change.kind() != Kind.COUNT) {
					counts[change.kind() == Kind.ADD ? 0 : 1]++;
				}
			}
		}

		List<Operation> operations = new ArrayList<>(seen.size());
		for (Change change : seen) {
			int[] counts = rebuilt == null ? null : rebuilt.get(change.pile());
			if (counts != null) {
				if (counts[0] >= 0) {
					rebuild(viewer, change, counts[0], counts[1], operations);
					counts[0] = -1; // once for the pile
				}
			} else if (change.kind() == Kind.ADD) {
				operations.add(new AddGroundItem(change.id(), change.amount(), change.x(), change.y()));
			} else if (change.kind() == Kind.COUNT && shown(change.oldAmount()) != shown(change.amount())) {
				operations.add(new UpdateGroundItem(change.id(), change.x(), change.y(), change.oldAmount(),
						change.amount()));
			}
		}
		return operations;
	}

	/**
	 * Sends an item's piles on a tile afresh: as many removals as the client
	 * holds (what the player sees now, less what this tick added, plus what
	 * it took away), then each pile the player sees now.
	 * @param viewer The player's encoded name.
	 * @param change A change to the item on the tile.
	 * @param added The piles of it this tick added for the player.
	 * @param removed The piles of it this tick took away for the player.
	 * @param operations The operations to add to.
	 */
	private void rebuild(long viewer, Change change, int added, int removed, List<Operation> operations) {
		Region region = regions.get(change.x(), change.y());
		List<GroundItem> items = region == null ? null : region.groundItems();
		List<GroundItem> now = new ArrayList<>();
		if (items != null) {
			for (GroundItem item : items) {
				Position position = item.getPosition();
				if (item.getId() == change.id() && position.getX() == change.x() && position.getY() == change.y()
						&& position.getHeight() == change.plane() && item.isVisibleTo(viewer)) {
					now.add(item);
				}
			}
		}
		int held = Math.max(0, now.size() - added + removed);
		for (int i = 0; i < held; i++) {
			operations.add(new RemoveGroundItem(change.id(), change.x(), change.y()));
		}
		for (GroundItem item : now) {
			operations.add(new AddGroundItem(item.getId(), item.getAmount(), change.x(), change.y()));
		}
	}

	/**
	 * Gets the amount the client shows for an amount.
	 * @param amount The amount.
	 * @return The amount shown.
	 */
	private static int shown(int amount) {
		return Math.min(amount, 0xFFFF);
	}

	/**
	 * Forgets this tick's changes, once every player has been sent them.
	 * Called after each tick's synchronization.
	 */
	public void endTick() {
		for (int key : changedSquares) {
			changes[key] = null;
		}
		changedSquares.clear();
	}

	/**
	 * Forgets every item, timer and change (for tests, with the map cleared).
	 */
	public void clear() {
		timers.clear();
		endTick();
		size = 0;
	}

	/**
	 * Gets the key of the map square (64 by 64 tiles) a tile is in.
	 * @param x The tile's x coordinate.
	 * @param y The tile's y coordinate.
	 * @return The key.
	 */
	private static int squareKey(int x, int y) {
		return x >> 6 << 8 | y >> 6;
	}

	/**
	 * Gets the key of an item on a tile.
	 * @param id The item's id.
	 * @param x The tile's x coordinate.
	 * @param y The tile's y coordinate.
	 * @return The key.
	 */
	private static long pileKey(int id, int x, int y) {
		return (long) id << 32 | (long) x << 16 | y;
	}

}
