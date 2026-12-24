package org.apollo.game.model;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.Service;
import org.apollo.fs.IndexedFileSystem;
import org.apollo.fs.parser.ItemDefinitionParser;
import org.apollo.fs.parser.StaticObjectDefinitionParser;
import org.apollo.game.command.CommandDispatcher;
import org.apollo.game.event.impl.ProjectileEvent;
import org.apollo.game.event.impl.TileGraphicEvent;
import org.apollo.game.model.area.AreaMap;
import org.apollo.game.model.def.EquipmentDefinition;
import org.apollo.game.model.def.ItemDefinition;
import org.apollo.game.model.def.ItemWeights;
import org.apollo.game.model.def.UntradeableItems;
import org.apollo.game.model.def.StaticObjectDefinition;
import org.apollo.game.model.region.CollisionMap;
import org.apollo.game.model.region.GroundItems;
import org.apollo.game.model.region.MapLoader;
import org.apollo.game.model.region.PathFinder;
import org.apollo.game.model.region.RegionRepository;
import org.apollo.game.scheduling.ScheduledTask;
import org.apollo.game.scheduling.Scheduler;
import org.apollo.game.scheduling.impl.SkillNormalizationTask;
import org.apollo.io.EquipmentDefinitionParser;
import org.apollo.util.CharacterRepository;
import org.apollo.util.NameUtil;
import org.apollo.util.plugin.PluginManager;

/**
 * The world class is a singleton which contains objects like the
 * {@link CharacterRepository} for players and NPCs. It should only contain
 * things relevant to the in-game world and not classes which deal with I/O and
 * such (these may be better off inside some custom {@link Service} or other
 * code, however, the circumstances are rare).
 * @author Graham
 */
public final class World {

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(World.class.getName());

	/**
	 * The world.
	 */
	private static final World world = new World();

	/**
	 * Represents the different status codes for registering a player.
	 * @author Graham
	 */
	public enum RegistrationStatus {

		/**
		 * Indicates the world is full.
		 */
		WORLD_FULL,

		/**
		 * Indicates that the player is already online.
		 */
		ALREADY_ONLINE,

		/**
		 * Indicates that the player was registered successfully.
		 */
		OK;
	}

	/**
	 * Gets the world.
	 * @return The world.
	 */
	public static World getWorld() {
		return world;
	}

	/**
	 * The scheduler.
	 */
	// TODO: better place than here?
	private final Scheduler scheduler = new Scheduler();

	/**
	 * The command dispatcher.
	 */
	// TODO: better place than here?
	private final CommandDispatcher dispatcher = new CommandDispatcher();

	// TODO: better place than here!!
	private PluginManager pluginManager;

	/**
	 * The {@link CharacterRepository} of {@link Player}s.
	 */
	private final CharacterRepository<Player> playerRepository = new CharacterRepository<Player>(WorldConstants.MAXIMUM_PLAYERS);

	/**
	 * The players in the world by encoded name: see
	 * {@link Player#getEncodedName()}.
	 */
	private final Map<Long, Player> playersByName = new HashMap<>();

	/**
	 * The map's regions: collision flags and objects.
	 */
	private final RegionRepository regionRepository = new RegionRepository();

	/**
	 * The map's collision flags.
	 */
	private final CollisionMap collisionMap = new CollisionMap(regionRepository);

	/**
	 * The path finder, for the game thread.
	 */
	private final PathFinder pathFinder = new PathFinder(collisionMap);

	/**
	 * The items lying on the ground.
	 */
	private final GroundItems groundItems = new GroundItems(regionRepository, this::getTick);

	/**
	 * The parts of the map with rules of their own.
	 */
	private final AreaMap areaMap = new AreaMap();

	/**
	 * The order players are processed in each tick, and its PID swaps.
	 */
	private final PidOrder pidOrder = new PidOrder(new Random());

	/**
	 * Players registered since the last pulse, whose login listeners have not
	 * yet been notified. Players are registered from network threads.
	 */
	private final Queue<Player> newPlayers = new ConcurrentLinkedQueue<>();

	/**
	 * The login listeners.
	 */
	private final List<LoginListener> loginListeners = new CopyOnWriteArrayList<>();

	/**
	 * The logout listeners.
	 */
	private final List<LogoutListener> logoutListeners = new CopyOnWriteArrayList<>();

	/**
	 * The number of pulses since the server started.
	 */
	private long tick;

	/**
	 * Creates the world.
	 */
	private World() {

	}

	/**
	 * Initialises the world by loading definitions from the specified file
	 * system.
	 * @param cache The game cache revision, which selects the matching
	 * {@code data/equipment-<cache>.dat} file.
	 * @param fs The file system.
	 * @param mgr The plugin manager. TODO move this.
	 * @throws IOException if an I/O error occurs.
	 */
	public void init(int cache, IndexedFileSystem fs, PluginManager mgr) throws IOException {
		logger.info("Loading item definitions...");
		ItemDefinitionParser itemParser = new ItemDefinitionParser(fs);
		ItemDefinition[] itemDefs = itemParser.parse();
		ItemDefinition.init(itemDefs);
		logger.info("Done (loaded " + itemDefs.length + " item definitions).");

		logger.info("Loading equipment definitions...");
		int nonNull = 0;
		try (InputStream is = new BufferedInputStream(new FileInputStream("data/equipment-" + cache + ".dat"))) {
			EquipmentDefinitionParser equipParser = new EquipmentDefinitionParser(is);
			EquipmentDefinition[] equipDefs = equipParser.parse();
			for (EquipmentDefinition def : equipDefs) {
				if (def != null) {
					nonNull++;
				}
			}
			EquipmentDefinition.init(equipDefs);
		}
		logger.info("Done (loaded " + nonNull + " equipment definitions).");

		logger.info("Loading object definitions...");
		StaticObjectDefinition[] objectDefs = new StaticObjectDefinitionParser(fs).parse();
		StaticObjectDefinition.init(objectDefs);
		logger.info("Done (loaded " + objectDefs.length + " object definitions).");

		logger.info("Loading the map...");
		long start = System.nanoTime();
		MapLoader.Summary map = new MapLoader(fs, regionRepository, collisionMap).load();
		logger.info("Done (loaded " + map.squares() + " map squares and " + map.objects() + " objects, "
				+ map.flaggedObjects() + " of them blocking, in " + (System.nanoTime() - start) / 1_000_000 + " ms).");

		File weightFile = new File("data/item-weights.txt");
		if (weightFile.exists()) {
			logger.info("Loading item weights...");
			try (Reader reader = new FileReader(weightFile, StandardCharsets.UTF_8)) {
				logger.info("Done (loaded " + ItemWeights.load(reader) + " item weights).");
			}
		}

		File untradeableFile = new File("data/untradeable-items.txt");
		if (untradeableFile.exists()) {
			logger.info("Loading untradeable items...");
			try (Reader reader = new FileReader(untradeableFile, StandardCharsets.UTF_8)) {
				logger.info("Done (loaded " + UntradeableItems.load(reader) + " untradeable items).");
			}
		}

		// plugins have scheduled their tasks by now, so a hit that lands on
		// the tick a player heals has landed first
		schedule(new SkillNormalizationTask(playerRepository, this::getTick));

		this.pluginManager = mgr; // TODO move!!
	}

	/**
	 * Gets the character repository. NOTE:
	 * {@link CharacterRepository#add(Character)} and
	 * {@link CharacterRepository#remove(Character)} should not be called
	 * directly! These mutation methods are not guaranteed to work in future
	 * releases!
	 * <p>
	 * Instead, use the {@link World#register(Player)} and
	 * {@link World#unregister(Player)} methods which do the same thing and
	 * will continue to work as normal in future releases.
	 * @return The character repository.
	 */
	public CharacterRepository<Player> getPlayerRepository() {
		return playerRepository;
	}

	/**
	 * Registers the specified player.
	 * @param player The player.
	 * @return A {@link RegistrationStatus}.
	 */
	public RegistrationStatus register(final Player player) {
		if (playersByName.containsKey(player.getEncodedName())) {
			return RegistrationStatus.ALREADY_ONLINE;
		}

		boolean success = playerRepository.add(player);
		if (success) {
			playersByName.put(player.getEncodedName(), player);
			pidOrder.add(player);
			logger.info("Registered player: " + player + " [online=" + playerRepository.size() + "]");
			newPlayers.add(player);
			return RegistrationStatus.OK;
		} else {
			logger.warning("Failed to register player (server full): " + player + " [online=" + playerRepository.size() + "]");
			return RegistrationStatus.WORLD_FULL;
		}
	}

	/**
	 * Gets the player online with the specified name. Names that are the same
	 * player ("mod ash", "Mod_Ash") are treated as equal.
	 * @param name The player's name.
	 * @return The player, or {@code null} if they are not online.
	 */
	public Player getPlayer(String name) {
		return NameUtil.isValidName(name) ? playersByName.get(NameUtil.encodeBase37(name)) : null;
	}

	/**
	 * Checks if the specified player is online.
	 * @param name The player's name.
	 * @return {@code true} if so, {@code false} if not.
	 */
	public boolean isPlayerOnline(String name) {
		return getPlayer(name) != null;
	}

	/**
	 * Unregisters the specified player. They forget the state content kept on
	 * them, which may refer to other players.
	 * @param player The player.
	 */
	public void unregister(Player player) {
		if (playerRepository.remove(player)) {
			playersByName.remove(player.getEncodedName(), player);
			pidOrder.remove(player);
			player.clearAttributes();
			logger.info("Unregistered player: " + player + " [online=" + playerRepository.size() + "]");
		} else {
			logger.warning("Could not find player to unregister: " + player + "!");
		}
	}

	/**
	 * Schedules a new task.
	 * @param task The {@link ScheduledTask}.
	 */
	public void schedule(ScheduledTask task) {
		scheduler.schedule(task);
	}

	/**
	 * Welcomes the players who have logged in since the last pulse: sends them
	 * what every player is sent first, and notifies the login listeners.
	 * Called every pulse before any packet is handled, so that nothing a
	 * player does can come before content has set them up.
	 */
	public void welcomeNewPlayers() {
		Player player;
		while ((player = newPlayers.poll()) != null) {
			if (player.isActive()) {
				try {
					player.sendInitialEventsIfPending();
				} catch (Throwable t) {
					// even an Error: there may be others to welcome
					logger.log(Level.SEVERE, "Error welcoming " + player + ".", t);
				}
				notifyLoginListeners(player);
			}
		}
	}

	/**
	 * Moves the world on by a tick: the items on the ground, scheduled tasks
	 * and PIDs.
	 */
	public void pulse() {
		tick++;

		groundItems.pulse(); // before tasks: an item gone this tick is gone to them
		scheduler.pulse();
		pidOrder.pulse(tick);
	}

	/**
	 * Gets the map's regions.
	 * @return The region repository.
	 */
	public RegionRepository getRegionRepository() {
		return regionRepository;
	}

	/**
	 * Gets the map's collision flags.
	 * @return The collision map.
	 */
	public CollisionMap getCollisionMap() {
		return collisionMap;
	}

	/**
	 * Gets the path finder. It is not thread-safe: use it on the game thread.
	 * @return The path finder.
	 */
	public PathFinder getPathFinder() {
		return pathFinder;
	}

	/**
	 * Gets the items lying on the ground.
	 * @return The ground items.
	 */
	public GroundItems getGroundItems() {
		return groundItems;
	}

	/**
	 * Gets the parts of the map with rules of their own.
	 * @return The area map.
	 */
	public AreaMap getAreaMap() {
		return areaMap;
	}

	/**
	 * Gets the order players are processed in each tick.
	 * @return The PID order.
	 */
	public PidOrder getPidOrder() {
		return pidOrder;
	}

	/**
	 * Shows a projectile to every player who can see the character firing it:
	 * the character itself, if a player, and the players it sees. A player
	 * whose loaded map does not hold both ends is skipped (the client could
	 * not place it). Call it on the game thread, outside synchronization.
	 * @param source The character firing it.
	 * @param projectile The projectile.
	 */
	public void sendProjectile(Character source, Projectile projectile) {
		if (source instanceof Player player) {
			sendProjectile(player, projectile);
		}
		for (Player viewer : source.getLocalPlayerList()) {
			sendProjectile(viewer, projectile);
		}
	}

	/**
	 * Sends a projectile to one player, if their loaded map holds both ends.
	 * @param viewer The player.
	 * @param projectile The projectile.
	 */
	private static void sendProjectile(Player viewer, Projectile projectile) {
		if (!viewer.hasLastKnownRegion()) {
			return;
		}
		Position region = viewer.getLastKnownRegion();
		Position source = projectile.source();
		Position destination = projectile.destination();
		if (source.getHeight() == viewer.getPosition().getHeight() && inLoadedMap(source, region)
				&& inLoadedMap(destination, region)) {
			viewer.send(new ProjectileEvent(region, projectile));
		}
	}

	/**
	 * Plays a graphic on a tile, to every player who can see a character (the
	 * one who caused it): the character itself, if a player, and the players
	 * it sees. A player whose loaded map does not hold the tile, or who is on
	 * another plane, is skipped. Call it on the game thread, outside
	 * synchronization.
	 * @param source The character.
	 * @param position The tile.
	 * @param graphic The graphic.
	 */
	public void sendGraphic(Character source, Position position, Graphic graphic) {
		if (source instanceof Player player) {
			sendGraphic(player, position, graphic);
		}
		for (Player viewer : source.getLocalPlayerList()) {
			sendGraphic(viewer, position, graphic);
		}
	}

	/**
	 * Plays a graphic on a tile to one player, if they can see it.
	 * @param viewer The player.
	 * @param position The tile.
	 * @param graphic The graphic.
	 */
	private static void sendGraphic(Player viewer, Position position, Graphic graphic) {
		if (viewer.hasLastKnownRegion() && position.getHeight() == viewer.getPosition().getHeight()
				&& inLoadedMap(position, viewer.getLastKnownRegion())) {
			viewer.send(new TileGraphicEvent(viewer.getLastKnownRegion(), position, graphic));
		}
	}

	/**
	 * Gets the players standing within a distance of a character, other than
	 * itself: for what hits everyone around it. They are found among the
	 * players the character sees, so it costs the same however many are
	 * online.
	 * @param character The character.
	 * @param distance The distance, in tiles counted the long way: 1 is the 3
	 * by 3 tiles round it.
	 * @return The players, a new list.
	 */
	public List<Player> getPlayersNear(Character character, int distance) {
		Position position = character.getPosition();
		List<Player> near = new ArrayList<>();
		for (Player other : character.getLocalPlayerList()) {
			Position there = other.getPosition();
			if (other != character && other.isActive() && there.getHeight() == position.getHeight()
					&& Math.abs(there.getX() - position.getX()) <= distance
					&& Math.abs(there.getY() - position.getY()) <= distance) {
				near.add(other);
			}
		}
		return near;
	}

	/**
	 * Gets whether a tile is inside the 104 by 104 map a player has loaded.
	 * @param position The tile.
	 * @param region The region the player last loaded.
	 * @return {@code true} if it is.
	 */
	private static boolean inLoadedMap(Position position, Position region) {
		int x = position.getLocalX(region);
		int y = position.getLocalY(region);
		return x >= 0 && y >= 0 && x < PathFinder.SIZE && y < PathFinder.SIZE;
	}

	/**
	 * Notifies the login listeners that a player has logged in.
	 * @param player The player.
	 */
	private void notifyLoginListeners(Player player) {
		for (LoginListener listener : loginListeners) {
			try {
				listener.playerLoggedIn(player);
			} catch (Throwable t) {
				// even an Error: a plugin's mistake must not cost anyone else
				logger.log(Level.SEVERE, "Error in login listener " + listener.getClass().getName() + " for " + player + ".", t);
			}
		}
	}

	/**
	 * Adds a listener which is notified, on the game thread, when a player has
	 * logged in.
	 * @param listener The listener.
	 */
	public void addLoginListener(LoginListener listener) {
		loginListeners.add(listener);
	}

	/**
	 * Gets whether a player may log out now: whether every logout listener
	 * lets them. One that fails has no say, or nobody could ever leave.
	 * @param player The player.
	 * @return {@code true} if they may.
	 */
	public boolean mayLogOut(Player player) {
		for (LogoutListener listener : logoutListeners) {
			try {
				if (!listener.mayLogOut(player)) {
					return false;
				}
			} catch (Throwable t) {
				logger.log(Level.SEVERE, "Error in logout listener " + listener.getClass().getName() + " for " + player + ".", t);
			}
		}
		return true;
	}

	/**
	 * Adds a listener which is asked, on the game thread, whether a player may
	 * log out.
	 * @param listener The listener.
	 */
	public void addLogoutListener(LogoutListener listener) {
		logoutListeners.add(listener);
	}

	/**
	 * Gets the number of pulses since the server started. Content uses it to
	 * time events (e.g. weapon attack speeds) in game ticks.
	 * @return The current tick.
	 */
	public long getTick() {
		return tick;
	}

	/**
	 * Gets the command dispatcher. TODO should this be here?
	 * @return The command dispatcher.
	 */
	public CommandDispatcher getCommandDispatcher() {
		return dispatcher;
	}

	/**
	 * Gets the plugin manager. TODO should this be here?
	 * @return The plugin manager.
	 */
	public PluginManager getPluginManager() {
		return pluginManager;
	}

}
