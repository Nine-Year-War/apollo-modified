package org.apollo.net.release.r317;

import org.apollo.game.event.impl.SetPlayerActionEvent;
import org.apollo.net.codec.game.DataTransformation;
import org.apollo.net.codec.game.DataType;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.game.GamePacketBuilder;
import org.apollo.net.meta.PacketType;
import org.apollo.net.release.EventEncoder;

/**
 * An {@link EventEncoder} for the {@link SetPlayerActionEvent}.
 */
public final class SetPlayerActionEventEncoder extends EventEncoder<SetPlayerActionEvent> {

	@Override
	public GamePacket encode(SetPlayerActionEvent event) {
		GamePacketBuilder builder = new GamePacketBuilder(104, PacketType.VARIABLE_BYTE);
		builder.put(DataType.BYTE, DataTransformation.NEGATE, event.getOption());
		// the client lists the option below the others when this is zero
		builder.put(DataType.BYTE, DataTransformation.ADD, event.isPrimary() ? 1 : 0);
		builder.putString(event.getText() == null ? "null" : event.getText());
		return builder.toGamePacket();
	}

}
