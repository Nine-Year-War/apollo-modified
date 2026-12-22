package org.apollo.net.release.r317;

import org.apollo.game.event.impl.MagicOnPlayerEvent;
import org.apollo.net.codec.game.DataOrder;
import org.apollo.net.codec.game.DataTransformation;
import org.apollo.net.codec.game.DataType;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.game.GamePacketReader;
import org.apollo.net.release.EventDecoder;

/**
 * An {@link EventDecoder} for the {@link MagicOnPlayerEvent} (packet 249):
 * the player's index (big endian, 128 added to the low byte), then the
 * spell's button (little endian), as the client's {@code castSpellOnPlayer}
 * writes them.
 */
public final class MagicOnPlayerEventDecoder extends EventDecoder<MagicOnPlayerEvent> {

	@Override
	public MagicOnPlayerEvent decode(GamePacket packet) {
		GamePacketReader reader = new GamePacketReader(packet);
		int index = (int) reader.getUnsigned(DataType.SHORT, DataTransformation.ADD);
		int spellId = (int) reader.getUnsigned(DataType.SHORT, DataOrder.LITTLE);
		return new MagicOnPlayerEvent(index, spellId);
	}

}
