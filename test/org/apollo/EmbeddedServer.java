package org.apollo;

import java.io.File;
import java.nio.file.Path;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.game.GameService;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.game.model.def.StaticObjectDefinition;
import org.apollo.game.model.obj.StaticObject;
import org.apollo.game.model.region.CollisionMap;
import org.apollo.game.model.region.Region;
import org.apollo.io.player.impl.BinaryPlayerLoader;
import org.apollo.io.player.impl.BinaryPlayerSaver;
import org.apollo.login.LoginService;
import org.apollo.net.release.r317.Release317;
import org.apollo.util.plugin.PluginContext;
import org.apollo.util.plugin.PluginManager;
import org.junit.jupiter.api.Assumptions;

/**
 * The whole server, for tests that play on it: the 377 cache, and every plugin
 * as it is installed. Only the ports and the clock are missing: tests make the
 * pulses themselves, and connect with an {@link EmbeddedClient}.
 * <p>
 * There is one in a JVM, for good, as the plugins' listeners and tasks stay in
 * the world. A test class that starts it has a JVM of its own (see
 * {@code pom.xml}).
 */
final class EmbeddedServer {

	/**
	 * The cache.
	 */
	private static final File CACHE = new File("data/fs/377");

	/**
	 * The services, or {@code null} if it has not been started.
	 */
	static ServerContext context;

	/**
	 * The game.
	 */
	static GameService game;

	/**
	 * An object on the map, and a tile it can be used from.
	 * @param object The object.
	 * @param beside The tile.
	 */
	record Place(StaticObject object, Position beside) {

	}

	/**
	 * Starts the server, in the order {@link Server} does. Without the cache,
	 * the tests are skipped instead.
	 * @param saves Where its players' games are saved.
	 * @throws Exception if it does not start.
	 */
	static void start(Path saves) throws Exception {
		Assumptions.assumeTrue(CACHE.isDirectory(), "the 377 cache is not in data/fs/377");
		game = new GameService();
		LoginService login = new LoginService(new BinaryPlayerLoader(saves), new BinaryPlayerSaver(saves));
		context = new ServerContext(new Release317(), new ServerConfig(317, 377, 1, 2, 3, 0, null), new ServiceManager(game, login));

		PluginManager plugins = new PluginManager(new PluginContext(context));
		plugins.start();
		login.start(); // but not the game, which would start the clock
		World.getWorld().init(377, new IndexedFileSystem(CACHE, true), plugins);
	}

	/**
	 * Stops the server, which saves everyone.
	 * @return {@code false} if it was never started.
	 */
	static boolean stop() {
		if (context == null) {
			return false;
		}
		context.getServiceManager().stopAll();
		return true;
	}

	/**
	 * Runs some pulses.
	 * @param pulses How many.
	 */
	static void pulse(int pulses) {
		for (int i = 0; i < pulses; i++) {
			game.pulse();
		}
	}

	/**
	 * Logs a player in and puts them somewhere.
	 * @param name Their name.
	 * @param x Their x coordinate.
	 * @param y Their y coordinate.
	 * @return Their client.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	static EmbeddedClient logIn(String name, int x, int y) throws InterruptedException {
		EmbeddedClient client = new EmbeddedClient(context, name);
		Player player = client.enter();
		pulse(1);
		player.teleport(new Position(x, y));
		pulse(1);
		return client;
	}

	/**
	 * Logs a player who has just left back in, once their save is written.
	 * @param name Their name.
	 * @return Their client, let in but not in the world yet.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	static EmbeddedClient comeBack(String name) throws InterruptedException {
		EmbeddedClient client;
		do {
			client = new EmbeddedClient(context, name);
			while (client.player() == null && !client.isAnswered()) {
				Thread.sleep(1);
			}
		} while (client.player() == null);
		return client;
	}

	/**
	 * Finds an object on the map that can be used from a tile next to it.
	 * @param id The object's id.
	 * @return The first there is, and the tile.
	 */
	static Place find(int id) {
		CollisionMap collision = World.getWorld().getCollisionMap();
		for (Region region : World.getWorld().getRegionRepository().getRegions()) {
			for (StaticObject object : region.getObjects()) {
				if (object.id() != id) {
					continue;
				}
				StaticObjectDefinition definition = object.getDefinition();
				boolean turned = object.rotation() % 2 == 1;
				int width = turned ? definition.getLength() : definition.getWidth();
				int length = turned ? definition.getWidth() : definition.getLength();
				int sides = definition.getInteractionSides();
				sides = sides << object.rotation() & 0xF | sides >> 4 - object.rotation();
				Position at = object.position();
				for (int x = at.getX() - 1; x <= at.getX() + width; x++) {
					for (int y = at.getY() - 1; y <= at.getY() + length; y++) {
						if (collision.getFlags(x, y, at.getHeight()) == 0
								&& collision.reachedObject(x, y, at.getHeight(), at.getX(), at.getY(), width, length, sides)) {
							return new Place(object, new Position(x, y, at.getHeight()));
						}
					}
				}
			}
		}
		throw new AssertionError("there is no object " + id + " to be reached on the map");
	}

	private EmbeddedServer() {

	}

}
