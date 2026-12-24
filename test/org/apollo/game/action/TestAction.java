package org.apollo.game.action;

import static org.junit.jupiter.api.Assertions.*;

import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.game.model.Character;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.Test;

/**
 * Tests what characters do, one thing at a time.
 */
public class TestAction {

	/**
	 * Tests an action that fails as it is stopped: whatever stopped it, such
	 * as a step or a killing blow, goes on, and the character is free.
	 */
	@Test
	public void testFailingToStop() {
		Logger logger = Logger.getLogger(Character.class.getName());
		logger.setLevel(Level.OFF);
		try {
			Player player = new Player(new PlayerCredentials("player", "password", 0, 0), new Position(3222, 3222));
			Action<Player> failing = new Action<>(1, false, player) {

				@Override
				public void execute() {
					/* waits to be stopped */
				}

				@Override
				public void stop() {
					super.stop();
					throw new NoSuchMethodError("stopping, for this test");
				}

			};
			assertTrue(player.startAction(failing));
			player.stopAction();
			assertNull(player.getAction());
			assertFalse(failing.isRunning());
		} finally {
			logger.setLevel(null);
		}
	}

}
