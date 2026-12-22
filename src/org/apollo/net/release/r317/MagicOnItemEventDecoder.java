package org.apollo.net.release.r317;

import org.apollo.game.event.impl.MagicOnItemEvent;
import org.apollo.net.codec.game.DataTransformation;
import org.apollo.net.codec.game.DataType;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.game.GamePacketReader;
import org.apollo.net.release.EventDecoder;

/**
 * An {@link EventDecoder} for the {@link MagicOnItemEvent} (packet 237): the
 * item's slot, the item with 128 added to its low byte, the interface, then
 * the spell's button with 128 added to its low byte.
 */
public final class MagicOnItemEventDecoder extends EventDecoder<MagicOnItemEvent> {

	@Override
	public MagicOnItemEvent decode(GamePacket packet) {
		GamePacketReader reader = new GamePacketReader(packet);
		int slot = (int) reader.getUnsigned(DataType.SHORT);
		int id = (int) reader.getUnsigned(DataType.SHORT, DataTransformation.ADD);
		int interfaceId = (int) reader.getUnsigned(DataType.SHORT);
		int spellId = (int) reader.getUnsigned(DataType.SHORT, DataTransformation.ADD);
		return new MagicOnItemEvent(interfaceId, slot, id, spellId);
	}

}
