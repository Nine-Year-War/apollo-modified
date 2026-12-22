package org.apollo.net.release.r317;

import org.apollo.game.event.impl.MagicOnObjectEvent;
import org.apollo.net.codec.game.DataOrder;
import org.apollo.net.codec.game.DataTransformation;
import org.apollo.net.codec.game.DataType;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.game.GamePacketReader;
import org.apollo.net.release.EventDecoder;

/**
 * An {@link EventDecoder} for the {@link MagicOnObjectEvent} (packet 35): the
 * tile's x little endian, the spell's button and the tile's y with 128 added
 * to their low bytes, then the object little endian, as the client's
 * castSpellOnLoc writes them.
 */
public final class MagicOnObjectEventDecoder extends EventDecoder<MagicOnObjectEvent> {

	@Override
	public MagicOnObjectEvent decode(GamePacket packet) {
		GamePacketReader reader = new GamePacketReader(packet);
		int x = (int) reader.getUnsigned(DataType.SHORT, DataOrder.LITTLE);
		int spellId = (int) reader.getUnsigned(DataType.SHORT, DataTransformation.ADD);
		int y = (int) reader.getUnsigned(DataType.SHORT, DataTransformation.ADD);
		int id = (int) reader.getUnsigned(DataType.SHORT, DataOrder.LITTLE);
		return new MagicOnObjectEvent(id, x, y, spellId);
	}

}
