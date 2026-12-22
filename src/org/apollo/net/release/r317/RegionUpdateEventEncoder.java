package org.apollo.net.release.r317;

import org.apollo.game.event.impl.RegionUpdateEvent;
import org.apollo.game.event.impl.RegionUpdateEvent.AddGroundItem;
import org.apollo.game.event.impl.RegionUpdateEvent.Operation;
import org.apollo.game.event.impl.RegionUpdateEvent.RemoveGroundItem;
import org.apollo.game.event.impl.RegionUpdateEvent.UpdateGroundItem;
import org.apollo.game.model.Position;
import org.apollo.net.codec.game.DataOrder;
import org.apollo.net.codec.game.DataTransformation;
import org.apollo.net.codec.game.DataType;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.game.GamePacketBuilder;
import org.apollo.net.meta.PacketType;
import org.apollo.net.release.EventEncoder;

/**
 * An {@link EventEncoder} for the {@link RegionUpdateEvent}: the zone update
 * packet (60), the zone's local y as a byte and its local x negated, then
 * each operation as the client's zone packet reader reads it:
 * <ul>
 * <li>44, add an item: its id little endian with 128 added to the low byte,
 * the amount, then the tile within the zone (x in the high nibble);</li>
 * <li>156, remove an item: the tile with 128 added, then its id;</li>
 * <li>84, change an amount: the tile, the id, the old and new amounts.</li>
 * </ul>
 * The client keeps an amount in an unsigned short: a bigger one shows as the
 * most it can.
 */
public final class RegionUpdateEventEncoder extends EventEncoder<RegionUpdateEvent> {

	/**
	 * The zone packets.
	 */
	private static final int ADD = 44, REMOVE = 156, UPDATE = 84;

	/**
	 * The most an amount can show.
	 */
	static final int MAX_AMOUNT = 0xFFFF;

	@Override
	public GamePacket encode(RegionUpdateEvent event) {
		Position base = event.getBase();
		Position region = event.getRegion();

		GamePacketBuilder builder = new GamePacketBuilder(60, PacketType.VARIABLE_SHORT);
		builder.put(DataType.BYTE, region.getLocalY(base) & ~7);
		builder.put(DataType.BYTE, DataTransformation.NEGATE, region.getLocalX(base) & ~7);

		for (Operation operation : event.getOperations()) {
			int tile = (operation.x() & 7) << 4 | operation.y() & 7;
			switch (operation) {
				case AddGroundItem add -> {
					builder.put(DataType.BYTE, ADD);
					builder.put(DataType.SHORT, DataOrder.LITTLE, DataTransformation.ADD, add.id());
					builder.put(DataType.SHORT, shown(add.amount()));
					builder.put(DataType.BYTE, tile);
				}
				case RemoveGroundItem remove -> {
					builder.put(DataType.BYTE, REMOVE);
					builder.put(DataType.BYTE, DataTransformation.ADD, tile);
					builder.put(DataType.SHORT, remove.id());
				}
				case UpdateGroundItem update -> {
					builder.put(DataType.BYTE, UPDATE);
					builder.put(DataType.BYTE, tile);
					builder.put(DataType.SHORT, update.id());
					builder.put(DataType.SHORT, shown(update.oldAmount()));
					builder.put(DataType.SHORT, shown(update.newAmount()));
				}
			}
		}
		return builder.toGamePacket();
	}

	/**
	 * Gets the amount the client can show.
	 * @param amount The amount.
	 * @return The amount, at most {@link #MAX_AMOUNT}.
	 */
	static int shown(int amount) {
		return Math.min(amount, MAX_AMOUNT);
	}

}
