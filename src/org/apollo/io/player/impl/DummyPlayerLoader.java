package org.apollo.io.player.impl;

import org.apollo.game.GameConstants;
import org.apollo.game.model.Player;
import org.apollo.game.model.Player.PrivilegeLevel;
import org.apollo.io.player.PlayerLoader;
import org.apollo.io.player.PlayerLoaderResponse;
import org.apollo.net.codec.login.LoginConstants;
import org.apollo.security.PasswordHash;
import org.apollo.security.PlayerCredentials;

/**
 * A dummy {@link PlayerLoader} implementation used for testing purposes.
 * @author Graham
 */
public final class DummyPlayerLoader implements PlayerLoader {

	@Override
	public PlayerLoaderResponse loadPlayer(PlayerCredentials credentials) throws Exception {
		int status = LoginConstants.STATUS_OK;

		Player player = new Player(credentials.withoutPassword(), GameConstants.HOME);
		player.setPasswordHash(PasswordHash.of(credentials.getPassword()));
		player.setPrivilegeLevel(PrivilegeLevel.ADMINISTRATOR);
		player.setMembers(true);

		return new PlayerLoaderResponse(status, player);
	}

}
