package org.apollo.game.event.impl;

import org.apollo.game.event.Event;
import org.apollo.game.model.Position;
import org.apollo.game.model.Projectile;

/**
 * An {@link Event} sent to a player to show a projectile. The client places
 * it relative to the map it has loaded, so the event holds the region that
 * player last loaded too (see {@link org.apollo.game.model.World#sendProjectile}).
 */
public final class ProjectileEvent extends Event {

	/**
	 * The region the player last loaded.
	 */
	private final Position region;

	/**
	 * The projectile.
	 */
	private final Projectile projectile;

	/**
	 * Creates the event.
	 * @param region The region the player last loaded.
	 * @param projectile The projectile.
	 */
	public ProjectileEvent(Position region, Projectile projectile) {
		this.region = region;
		this.projectile = projectile;
	}

	/**
	 * Gets the region the player last loaded.
	 * @return The region.
	 */
	public Position getRegion() {
		return region;
	}

	/**
	 * Gets the projectile.
	 * @return The projectile.
	 */
	public Projectile getProjectile() {
		return projectile;
	}

}
