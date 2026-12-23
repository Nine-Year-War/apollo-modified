package org.apollo.login;

import java.util.Arrays;
import java.util.Optional;
import java.util.concurrent.Future;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.game.command.Command;
import org.apollo.game.command.CommandListener;
import org.apollo.game.model.Player;
import org.apollo.game.model.World;
import org.apollo.game.scheduling.ScheduledTask;
import org.apollo.net.codec.login.LoginConstants;
import org.apollo.security.PasswordHash;

/**
 * Implements a {@code ::changepassword} command, which takes the player's
 * password and a new one.
 * <p>
 * Hashing takes too long for the game thread, so a login thread does it (see
 * {@link LoginService#changePassword}). A task looks each tick whether it is
 * done, so the player is still only touched on the game thread. If they leave
 * before it is, their password stays as it was.
 */
final class ChangePasswordCommandListener implements CommandListener {

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(ChangePasswordCommandListener.class.getName());

	/**
	 * The fewest characters a new password has.
	 */
	private static final int MINIMUM_LENGTH = 5;

	/**
	 * How long a player must wait between two tries, in ticks: each keeps a
	 * thread busy that others need to log in, and is a guess at the password
	 * by whoever is sitting there.
	 */
	private static final int RETRY_TICKS = 10;

	/**
	 * The attribute holding the first tick the player may try again on:
	 * {@link Long#MAX_VALUE} whilst a try is not finished.
	 */
	private static final String NEXT_TRY = "login.next_password_change";

	/**
	 * The login service.
	 */
	private final LoginService loginService;

	/**
	 * Creates the listener.
	 * @param loginService The login service.
	 */
	ChangePasswordCommandListener(LoginService loginService) {
		this.loginService = loginService;
	}

	@Override
	public void execute(Player player, Command command) {
		String[] words = command.getArguments();
		if (words.length < 2) {
			player.sendMessage("Syntax: ::changepassword [current password] [new password]");
			return;
		}

		// a password made on the login screen may have spaces in it; one made
		// here cannot
		String current = String.join(" ", Arrays.copyOf(words, words.length - 1));
		String replacement = words[words.length - 1];

		if (replacement.length() < MINIMUM_LENGTH || replacement.length() > LoginConstants.MAXIMUM_PASSWORD_LENGTH) {
			player.sendMessage("Your new password must be " + MINIMUM_LENGTH + " to " + LoginConstants.MAXIMUM_PASSWORD_LENGTH
					+ " characters long.");
			return;
		}
		if (!replacement.chars().allMatch(ChangePasswordCommandListener::isTypeable)) {
			player.sendMessage("Your new password has a character in it that the login screen doesn't take.");
			return;
		}

		Object nextTry = player.getAttribute(NEXT_TRY);
		if (nextTry != null && World.getWorld().getTick() < (long) nextTry) {
			player.sendMessage("Wait a few seconds before you try that again.");
			return;
		}
		player.setAttribute(NEXT_TRY, Long.MAX_VALUE);
		World.getWorld().schedule(new Change(player, loginService.changePassword(player.getPasswordHash(), current, replacement)));
	}

	/**
	 * Checks if a character can be typed on the client's login screen. The
	 * chat box takes one more than it does, the backtick: a password with one
	 * would keep its player out for good.
	 * @param character The character.
	 * @return {@code true} if it can.
	 */
	private static boolean isTypeable(int character) {
		return character > ' ' && character <= '~' && character != '`';
	}

	/**
	 * Waits for a player's new password to be hashed, and gives it to them.
	 */
	private static final class Change extends ScheduledTask {

		/**
		 * The player.
		 */
		private final Player player;

		/**
		 * The new hash, or nothing if the current password was wrong.
		 */
		private final Future<Optional<PasswordHash>> hash;

		/**
		 * Creates the task.
		 * @param player The player.
		 * @param hash The new hash.
		 */
		private Change(Player player, Future<Optional<PasswordHash>> hash) {
			super(1, false);
			this.player = player;
			this.hash = hash;
		}

		@Override
		public void execute() {
			if (!player.isActive()) {
				stop(); // saved already, with the password they had
			} else if (hash.isDone()) {
				stop();
				player.setAttribute(NEXT_TRY, World.getWorld().getTick() + RETRY_TICKS);
				player.sendMessage(finish());
			}
		}

		/**
		 * Gives the player the new password, if they knew the old one.
		 * @return What to tell them.
		 */
		private String finish() {
			if (hash.state() != Future.State.SUCCESS) {
				logger.log(Level.SEVERE, "Unable to change " + player.getName() + "'s password.",
						hash.state() == Future.State.FAILED ? hash.exceptionNow() : null);
				return "Your password couldn't be changed.";
			}

			Optional<PasswordHash> replacement = hash.resultNow();
			if (replacement.isEmpty()) {
				return "That isn't your current password.";
			}
			player.setPasswordHash(replacement.get());
			player.requestSave();
			return "Your password has been changed.";
		}

	}

}
