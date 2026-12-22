package org.apollo.net.release.r317;

import org.apollo.game.event.impl.ClearRegionEvent;
import org.apollo.game.model.Position;
import org.apollo.net.codec.game.DataTransformation;
import org.apollo.net.codec.game.DataType;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.game.GamePacketBuilder;
import org.apollo.net.release.EventEncoder;

/**
 * An {@link EventEncoder} for the {@link ClearRegionEvent}: the zone clear
 * packet (64), the zone's local x negated, then its local y subtracted from
 * 128, as the client reads them. The client clears the zone on the plane it
 * is on.
 */
public final class ClearRegionEventEncoder extends EventEncoder<ClearRegionEvent> {

	@Override
	public GamePacket encode(ClearRegionEvent event) {
		Position base = event.getBase();
		Position region = event.getRegion();
		GamePacketBuilder builder = new GamePacketBuilder(64);
		builder.put(DataType.BYTE, DataTransformation.NEGATE, region.getLocalX(base) & ~7);
		builder.put(DataType.BYTE, DataTransformation.SUBTRACT, region.getLocalY(base) & ~7);
		return builder.toGamePacket();
	}

}
