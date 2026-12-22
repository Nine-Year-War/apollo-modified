package org.apollo.net.release.r317;

import org.apollo.game.event.impl.MagicOnGroundItemEvent;
import org.apollo.net.codec.game.DataOrder;
import org.apollo.net.codec.game.DataTransformation;
import org.apollo.net.codec.game.DataType;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.game.GamePacketReader;
import org.apollo.net.release.EventDecoder;

/**
 * An {@link EventDecoder} for the {@link MagicOnGroundItemEvent} (packet 181):
 * the tile's y little endian, the item, the tile's x little endian, then the
 * spell's button with 128 added to its low byte, as the client's
 * castSpellOnGroundObj writes them.
 */
public final class MagicOnGroundItemEventDecoder extends EventDecoder<MagicOnGroundItemEvent> {

	@Override
	public MagicOnGroundItemEvent decode(GamePacket packet) {
		GamePacketReader reader = new GamePacketReader(packet);
		int y = (int) reader.getUnsigned(DataType.SHORT, DataOrder.LITTLE);
		int id = (int) reader.getUnsigned(DataType.SHORT);
		int x = (int) reader.getUnsigned(DataType.SHORT, DataOrder.LITTLE);
		int spellId = (int) reader.getUnsigned(DataType.SHORT, DataTransformation.ADD);
		return new MagicOnGroundItemEvent(id, x, y, spellId);
	}

}
