package org.apollo.game;

import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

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
	 * The number of times to unregister players per cycle. This is to ensure
	 * the saving threads don't get swamped with requests and slow everything
	 * down.
	 */
	private static final int UNREGISTERS_PER_CYCLE = 50;

	/**
	 * The scheduled executor service.
	 */
	private final ScheduledExecutorService scheduledExecutor = Executors.newSingleThreadScheduledExecutor(new NamedThreadFactory("GameService"));

	/**
	 * A queue of players to remove.
	 */
	private final Queue<Player> oldPlayers = new ConcurrentLinkedQueue<Player>();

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
	 * Called every pulse.
	 */
	public void pulse() {
		synchronized (this) {
			LoginService loginService = getContext().getService(LoginService.class);
			World world = World.getWorld();

			int unregistered = 0;
			Player old;
			while (unregistered < UNREGISTERS_PER_CYCLE && (old = oldPlayers.poll()) != null) {
				loginService.submitSaveRequest(old.getSession(), old);
				unregistered++;
			}

			// players' packets are handled in PID order (see PidOrder); the
			// order cannot change whilst the pulse holds the lock
			PidOrder pidOrder = world.getPidOrder();
			for (int pid = 0; pid < pidOrder.size(); pid++) {
				GameSession session = pidOrder.get(pid).getSession();
				if (session != null) {
					session.handlePendingEvents(chainGroup);
				}
			}

			world.pulse();

			synchronizer.synchronize();

			// send everything written this pulse in one write per client
			for (Player p : world.getPlayerRepository()) {
				GameSession session = p.getSession();
				if (session != null) {
					session.flush();
				}
			}
		}
	}

	/**
	 * Registers a player (may block!).
	 * @param player The player.
	 * @return A {@link RegistrationStatus}.
	 */
	public RegistrationStatus registerPlayer(Player player) {
		synchronized (this) {
			return World.getWorld().register(player);
		}
	}

	/**
	 * Registers a player and, if that succeeds, runs an action before the next
	 * pulse can start. The action runs whilst the game lock is held, so it must
	 * not block: it is meant for queueing work, e.g. on a channel's event loop,
	 * ahead of anything the next pulse does for the player.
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
	 * Unregisters a player. Returns immediately. The player is unregistered
	 * at the start of the next cycle.
	 * @param player The player.
	 */
	public void unregisterPlayer(Player player) {
		oldPlayers.add(player);
	}

	/**
	 * Finalizes the unregistration of a player.
	 * @param player The player.
	 */
	public void finalizePlayerUnregistration(Player player) {
		synchronized (this) {
			World.getWorld().unregister(player);
		}
	}

}
