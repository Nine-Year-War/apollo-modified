package org.apollo.net.release.r317;

import org.apollo.game.event.impl.OpenDialogueEvent;
import org.apollo.net.codec.game.DataOrder;
import org.apollo.net.codec.game.DataType;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.game.GamePacketBuilder;
import org.apollo.net.release.EventEncoder;

/**
 * An {@link EventEncoder} for the {@link OpenDialogueEvent} (packet 164): the
 * interface as a little endian short.
 */
public final class OpenDialogueEventEncoder extends EventEncoder<OpenDialogueEvent> {

	@Override
	public GamePacket encode(OpenDialogueEvent event) {
		GamePacketBuilder builder = new GamePacketBuilder(164);
		builder.put(DataType.SHORT, DataOrder.LITTLE, event.getInterfaceId());
		return builder.toGamePacket();
	}

}
