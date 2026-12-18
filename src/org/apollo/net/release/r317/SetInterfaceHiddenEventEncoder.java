package org.apollo.net.release.r317;

import org.apollo.game.event.impl.SetInterfaceHiddenEvent;
import org.apollo.net.codec.game.DataType;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.game.GamePacketBuilder;
import org.apollo.net.release.EventEncoder;

/**
 * An {@link EventEncoder} for the {@link SetInterfaceHiddenEvent} (packet 171).
 */
public final class SetInterfaceHiddenEventEncoder extends EventEncoder<SetInterfaceHiddenEvent> {

	@Override
	public GamePacket encode(SetInterfaceHiddenEvent event) {
		GamePacketBuilder builder = new GamePacketBuilder(171);
		builder.put(DataType.BYTE, event.isHidden() ? 1 : 0);
		builder.put(DataType.SHORT, event.getInterfaceId());
		return builder.toGamePacket();
	}

}
