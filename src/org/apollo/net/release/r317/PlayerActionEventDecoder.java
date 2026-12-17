package org.apollo.net.release.r317;

import org.apollo.game.event.impl.PlayerActionEvent;
import org.apollo.net.codec.game.DataOrder;
import org.apollo.net.codec.game.DataType;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.game.GamePacketReader;
import org.apollo.net.release.EventDecoder;

/**
 * An {@link EventDecoder} for the {@link PlayerActionEvent}. The 317 client
 * sends each of the five player options with its own opcode: the first as a
 * big-endian player index (opcode 128), the others little-endian (153, 73,
 * 139 and 39).
 */
public final class PlayerActionEventDecoder extends EventDecoder<PlayerActionEvent> {

	/**
	 * The option slot this decoder's opcode corresponds to.
	 */
	private final int option;

	/**
	 * The byte order of the player index.
	 */
	private final DataOrder order;

	/**
	 * Creates the decoder.
	 * @param option The option slot, from 1 to 5.
	 * @param order The byte order of the player index.
	 */
	public PlayerActionEventDecoder(int option, DataOrder order) {
		this.option = option;
		this.order = order;
	}

	@Override
	public PlayerActionEvent decode(GamePacket packet) {
		GamePacketReader reader = new GamePacketReader(packet);
		int index = (int) reader.getUnsigned(DataType.SHORT, order);
		return new PlayerActionEvent(option, index);
	}

}
