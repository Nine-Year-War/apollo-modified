package org.apollo.net.release.r317;

import org.apollo.game.event.impl.SelectTabEvent;
import org.apollo.net.codec.game.DataTransformation;
import org.apollo.net.codec.game.DataType;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.game.GamePacketBuilder;
import org.apollo.net.release.EventEncoder;

/**
 * An {@link EventEncoder} for the {@link SelectTabEvent} (packet 106): the
 * tab as a negated byte.
 */
public final class SelectTabEventEncoder extends EventEncoder<SelectTabEvent> {

	@Override
	public GamePacket encode(SelectTabEvent event) {
		GamePacketBuilder builder = new GamePacketBuilder(106);
		builder.put(DataType.BYTE, DataTransformation.NEGATE, event.getTab());
		return builder.toGamePacket();
	}

}
