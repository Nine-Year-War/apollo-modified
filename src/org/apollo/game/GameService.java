package org.apollo.game;

import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.Service;
import org.apollo.game.event.handler.chain.EventHandlerChainGroup;
import org.apollo.game.model.PidOrder;
import org.apollo.game.model.Player;
import org.apollo.game.model.World;
import org.apollo.game.model.World.RegistrationStatus;
import org.apollo.game.sync.ClientSynchronizer;
import org.apollo.io.EventHandlerChainParser;
import org.apollo.login.LoginService;
import org.apollo.net.session.GameSession;
import org.apollo.util.NamedThreadFactory;
import org.apollo.util.xml.XmlNode;
import org.apollo.util.xml.XmlParser;

/**
 * The {@link GameService} class schedules and manages the execution of the
 * {@link GamePulseHandler} class.
 * @author Graham
 */
public final class GameService extends Service {

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(GameService.class.getName());

	/**
	 * How often every player online is saved, in ticks (5 minutes): what a
	 * crash can cost them. They are all copied on the same tick, so an item
	 * that changed hands is saved with one player, not both or neither.
	 */
	static final int SAVE_TICKS = 500;

	/**
	 * The longest a player whose connection has closed is kept in the world by
	 * a {@link org.apollo.game.model.LogoutListener}, in ticks (a minute).
	 */
	static final int MAXIMUM_LOGOUT_TICKS = 100;

	/**
	 * How much longer than that a player who is dying may stay, in ticks: long
	 * enough to finish. Leaving first would save everything their death is
	 * about to cost them.
	 */
	static final int MAXIMUM_DYING_TICKS = 20;

	/**
	 * How long to wait for the last pulse when the server stops, in seconds.
	 */
	private static final int STOP_TIMEOUT = 10;

	/**
	 * A player whose connection has closed.
	 * @param player The player.
	 * @param since The tick it was noticed on.
	 */
	private record Departure(Player player, long since) {

	}

	/**
	 * The scheduled executor service.
	 */
	private final ScheduledExecutorService scheduledExecutor = Executors.newSingleThreadScheduledExecutor(new NamedThreadFactory("GameService"));

	/**
	 * A queue of players to remove, added to by the network threads.
	 */
	private final Queue<Player> oldPlayers = new ConcurrentLinkedQueue<Player>();

	/**
	 * The players who are on their way out of the world: those from the queue
	 * that may not have been allowed to leave yet.
	 */
	private final List<Departure> departures = new ArrayList<>();

	/**
	 * The {@link EventHandlerChainGroup}.
	 */
	private EventHandlerChainGroup chainGroup;

	/**
	 * The {@link ClientSynchronizer}.
	 */
	private ClientSynchronizer synchronizer;

	/**
	 * Creates the game service.
	 * @throws Exception if an error occurs during initialization.
	 */
	public GameService() throws Exception {
		init();
	}

	/**
	 * Gets the event handler chains.
	 * @return The event handler chains.
	 */
	public EventHandlerChainGroup getEventHandlerChains() {
		return chainGroup;
	}

	/**
	 * Initializes the game service.
	 * @throws Exception if an error occurs.
	 */
	private void init() throws Exception {
		try (InputStream is = new FileInputStream("data/events.xml")) {
			EventHandlerChainParser chainGroupParser = new EventHandlerChainParser(is);
			chainGroup = chainGroupParser.parse();
		}

		try (InputStream is = new FileInputStream("data/synchronizer.xml")) {
			XmlParser parser = new XmlParser();
			XmlNode rootNode = parser.parse(is);

			if (!rootNode.getName().equals("synchronizer")) {
				throw new Exception("Invalid root node name.");
			}

			XmlNode activeNode = rootNode.getChild("active");
			if (activeNode == null || !activeNode.hasValue()) {
				throw new Exception("No active node/value.");
			}

			Class<?> clazz = Class.forName(activeNode.getValue());
			synchronizer = (ClientSynchronizer) clazz.getDeclaredConstructor().newInstance();
		}
	}

	/**
	 * Starts the game service.
	 */
	@Override
	public void start() {
		scheduledExecutor.scheduleAtFixedRate(new GamePulseHandler(this), GameConstants.PULSE_DELAY, GameConstants.PULSE_DELAY, TimeUnit.MILLISECONDS);
	}

	/**
	 * Called every pulse. Each part of it is on its own: were one to fail, and
	 * to fail again on every pulse, the rest would never be reached, the
	 * world's clock among them, and the game would stand still for everyone.
	 */
	public void pulse() {
		synchronized (this) {
			World world = World.getWorld();

			// first, so that nothing a player sent before leaving is handled
			// once they have been saved
			attempt("letting players leave", () -> unregisterOldPlayers(world));
			attempt("welcoming players", world::welcomeNewPlayers);
			attempt("handling what players sent", () -> handleEvents(world));

			attempt("the world's pulse", world::pulse);

			attempt("synchronizing clients", synchronizer::synchronize);
			attempt("forgetting ground item changes", world.getGroundItems()::endTick); // every player has been sent them
			attempt("updating areas", () -> world.getAreaMap().update(world.getPlayerRepository())); // everyone has moved

			attempt("sending", () -> flush(world));
			attempt("saving", () -> save(world, world.getTick() % SAVE_TICKS == 0)); // last: nobody waits for it
		}
	}

	/**
	 * Does something that must not stop what comes after it. Whatever goes
	 * wrong is logged, even an {@link Error}: a plugin that recurses for ever,
	 * or memory running out, is no reason to stop the game.
	 * @param what What it is, for the log.
	 * @param part Does it.
	 */
	private static void attempt(String what, Runnable part) {
		try {
			part.run();
		} catch (Throwable t) {
			logger.log(Level.SEVERE, "Error whilst " + what + ".", t);
		}
	}

	/**
	 * Handles what players have sent, in PID order (see {@link PidOrder}),
	 * which cannot change whilst the pulse holds the lock.
	 * @param world The world.
	 */
	private void handleEvents(World world) {
		PidOrder pidOrder = world.getPidOrder();
		for (int pid = 0; pid < pidOrder.size(); pid++) {
			GameSession session = pidOrder.get(pid).getSession();
			if (session != null) {
				attempt("handling what a player sent", () -> session.handlePendingEvents(chainGroup));
			}
		}
	}

	/**
	 * Sends everything written this pulse, in one write per client.
	 * @param world The world.
	 */
	private void flush(World world) {
		for (Player player : world.getPlayerRepository()) {
			GameSession session = player.getSession();
			if (session != null) {
				attempt("sending to a player", session::flush);
			}
		}
	}

	/**
	 * Takes the players whose connections have closed out of the world, unless
	 * something keeps them there.
	 * @param world The world.
	 */
	private void unregisterOldPlayers(World world) {
		Player old;
		while ((old = oldPlayers.poll()) != null) {
			departures.add(new Departure(old, world.getTick()));
		}

		for (Iterator<Departure> it = departures.iterator(); it.hasNext();) {
			Departure departure = it.next();
			Player player = departure.player();
			int maximum = MAXIMUM_LOGOUT_TICKS + (player.isDead() ? MAXIMUM_DYING_TICKS : 0);
			if (world.getTick() - departure.since() >= maximum || world.mayLogOut(player)) {
				it.remove();
				attempt("logging a player out", () -> unregister(world, player));
			}
		}
	}

	/**
	 * Takes a player out of the world, saving them as they leave it.
	 * @param world The world.
	 * @param player The player.
	 */
	private void unregister(World world, Player player) {
		if (!player.isActive()) {
			return; // they have left already
		}

		attempt("ending what a player was doing", player::stopAction);
		attempt("closing a player's windows", player.getInterfaceSet()::close); // whoever opened them may have items to give back
		attempt("taking a player out of their area", () -> world.getAreaMap().leave(player)); // so may whoever runs it

		attempt("saving a player", () -> getContext().getService(LoginService.class).submitSaveRequest(player, true));
		world.unregister(player);
	}

	/**
	 * Saves players in the world: everyone, or those with a reason not to wait
	 * for that (see {@link Player#requestSave()}).
	 * @param world The world.
	 * @param everyone Whether to save everyone.
	 */
	private void save(World world, boolean everyone) {
		LoginService loginService = getContext().getService(LoginService.class);
		for (Player player : world.getPlayerRepository()) {
			if (player.takeSaveRequest() || everyone) {
				loginService.submitSaveRequest(player, false);
			}
		}
	}

	/**
	 * Stops the game: once the current pulse has finished there are no more,
	 * and every player leaves the world.
	 */
	@Override
	public void stop() {
		scheduledExecutor.shutdown();
		try {
			if (!scheduledExecutor.awaitTermination(STOP_TIMEOUT, TimeUnit.SECONDS)) {
				logger.warning("The last pulse has not finished: saving players anyway.");
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}

		synchronized (this) {
			World world = World.getWorld();
			for (Player player : world.getPlayerRepository()) {
				unregister(world, player);
			}
		}
	}

	/**
	 * Registers a player (may block!) and, if that succeeds, runs an action
	 * before the next pulse can start. The action runs whilst the game lock is
	 * held, so it must not block: it is meant for queueing work, e.g. on a
	 * channel's event loop, ahead of anything the next pulse does for the
	 * player.
	 * @param player The player.
	 * @param onRegistered The action to run if the player was registered.
	 * @return The registration status.
	 */
	public RegistrationStatus registerPlayer(Player player, Runnable onRegistered) {
		synchronized (this) {
			RegistrationStatus status = World.getWorld().register(player);
			if (status == RegistrationStatus.OK) {
				onRegistered.run();
			}
			return status;
		}
	}

	/**
	 * Unregisters a player. Returns immediately. The player is saved and
	 * unregistered at the start of the next cycle, or of the first one that
	 * no {@link org.apollo.game.model.LogoutListener} keeps them for.
	 * @param player The player.
	 */
	public void unregisterPlayer(Player player) {
		oldPlayers.add(player);
	}

}
