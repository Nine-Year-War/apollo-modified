package org.apollo.net.release.r317;

import org.apollo.game.event.impl.MultiCombatEvent;
import org.apollo.net.codec.game.DataType;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.game.GamePacketBuilder;
import org.apollo.net.release.EventEncoder;

/**
 * An {@link EventEncoder} for the {@link MultiCombatEvent} (packet 61): a
 * byte, 1 to show the crossed swords.
 */
public final class MultiCombatEventEncoder extends EventEncoder<MultiCombatEvent> {

	@Override
	public GamePacket encode(MultiCombatEvent event) {
		GamePacketBuilder builder = new GamePacketBuilder(61);
		builder.put(DataType.BYTE, event.isMultiCombat() ? 1 : 0);
		return builder.toGamePacket();
	}

}
