package org.apollo.net.release.r317;

import org.apollo.game.event.impl.PickupItemEvent;
import org.apollo.net.codec.game.DataOrder;
import org.apollo.net.codec.game.DataType;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.game.GamePacketReader;
import org.apollo.net.release.EventDecoder;

/**
 * An {@link EventDecoder} for the {@link PickupItemEvent} (packet 236): the
 * tile's y little endian, the item, then the tile's x little endian, as the
 * client's {@code useGroundObjOption2} ("Take") writes them.
 */
public final class PickupItemEventDecoder extends EventDecoder<PickupItemEvent> {

	@Override
	public PickupItemEvent decode(GamePacket packet) {
		GamePacketReader reader = new GamePacketReader(packet);
		int y = (int) reader.getUnsigned(DataType.SHORT, DataOrder.LITTLE);
		int id = (int) reader.getUnsigned(DataType.SHORT);
		int x = (int) reader.getUnsigned(DataType.SHORT, DataOrder.LITTLE);
		return new PickupItemEvent(id, x, y);
	}

}
