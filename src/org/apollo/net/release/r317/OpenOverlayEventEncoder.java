package org.apollo.net.release.r317;

import org.apollo.game.event.impl.OpenOverlayEvent;
import org.apollo.net.codec.game.DataOrder;
import org.apollo.net.codec.game.DataType;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.game.GamePacketBuilder;
import org.apollo.net.release.EventEncoder;

/**
 * An {@link EventEncoder} for the {@link OpenOverlayEvent} (packet 208): the
 * interface as a signed little endian short, -1 for none.
 */
public final class OpenOverlayEventEncoder extends EventEncoder<OpenOverlayEvent> {

	@Override
	public GamePacket encode(OpenOverlayEvent event) {
		GamePacketBuilder builder = new GamePacketBuilder(208);
		builder.put(DataType.SHORT, DataOrder.LITTLE, event.getInterfaceId());
		return builder.toGamePacket();
	}

}
