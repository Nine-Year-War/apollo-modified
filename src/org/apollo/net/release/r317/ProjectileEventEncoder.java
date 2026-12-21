package org.apollo.net.release.r317;

import org.apollo.game.event.impl.ProjectileEvent;
import org.apollo.game.model.Character;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.Projectile;
import org.apollo.net.codec.game.DataTransformation;
import org.apollo.net.codec.game.DataType;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.game.GamePacketBuilder;
import org.apollo.net.meta.PacketType;
import org.apollo.net.release.EventEncoder;

/**
 * An {@link EventEncoder} for the {@link ProjectileEvent}: a zone update
 * (packet 60) holding one projectile (zone packet 117), so the zone base and
 * the projectile arrive together.
 * <p>
 * The client reads the zone base as an 8 by 8 corner of its loaded map (y
 * first and plain, then x negated), then the projectile's tile within the
 * zone (x in the high nibble), the offset to its destination as signed bytes,
 * the target (-(index + 1) for a player, index + 1 for an NPC, 0 for none),
 * the graphic, the start and end heights, the cycles it appears and lands on,
 * the pitch and the offset.
 */
public final class ProjectileEventEncoder extends EventEncoder<ProjectileEvent> {

	/**
	 * The zone packet that adds a projectile.
	 */
	private static final int PROJECTILE = 117;

	@Override
	public GamePacket encode(ProjectileEvent event) {
		Projectile projectile = event.getProjectile();
		Position region = event.getRegion();
		Position source = projectile.source();
		Position destination = projectile.destination();
		int localX = source.getLocalX(region);
		int localY = source.getLocalY(region);

		GamePacketBuilder builder = new GamePacketBuilder(60, PacketType.VARIABLE_SHORT);
		builder.put(DataType.BYTE, localY & ~7);
		builder.put(DataType.BYTE, DataTransformation.NEGATE, localX & ~7);

		builder.put(DataType.BYTE, PROJECTILE);
		builder.put(DataType.BYTE, (localX & 7) << 4 | localY & 7);
		builder.put(DataType.BYTE, destination.getX() - source.getX());
		builder.put(DataType.BYTE, destination.getY() - source.getY());
		builder.put(DataType.SHORT, target(projectile.target()));
		builder.put(DataType.SHORT, projectile.graphic());
		builder.put(DataType.BYTE, projectile.startHeight());
		builder.put(DataType.BYTE, projectile.endHeight());
		builder.put(DataType.SHORT, projectile.delay());
		builder.put(DataType.SHORT, projectile.arrival());
		builder.put(DataType.BYTE, projectile.pitch());
		builder.put(DataType.BYTE, projectile.offset());
		return builder.toGamePacket();
	}

	/**
	 * Gets the client's id for a projectile's target.
	 * @param target The target, or null.
	 * @return The id.
	 */
	private static int target(Character target) {
		if (target == null) {
			return 0;
		}
		return target instanceof Player ? -(target.getIndex() + 1) : target.getIndex() + 1;
	}

}
