package org.apollo.net.release.r317;

import org.apollo.game.event.impl.ItemOptionEvent;
import org.apollo.net.codec.game.DataOrder;
import org.apollo.net.codec.game.DataTransformation;
import org.apollo.net.codec.game.DataType;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.game.GamePacketReader;
import org.apollo.net.release.EventDecoder;

/**
 * An {@link EventDecoder} for the {@link ItemOptionEvent}s: the packets the
 * client's {@code useObjOption} methods write for an item's own options. Each
 * orders and transforms the interface, slot and item differently:
 * <ul>
 * <li>122 (option 1): interface little endian +128, slot +128, item little
 * endian;</li>
 * <li>16 (option 3): item +128, slot little endian +128, interface little
 * endian +128;</li>
 * <li>75 (option 4): interface little endian +128, slot little endian, item
 * +128;</li>
 * <li>87 (option 5, "Drop"): item +128, interface, slot +128.</li>
 * </ul>
 * Option 2 (41) is decoded as an equip event.
 */
public final class ItemOptionEventDecoder extends EventDecoder<ItemOptionEvent> {

	/**
	 * The option this decoder's packet carries.
	 */
	private final int option;

	/**
	 * Creates the decoder for an option's packet.
	 * @param option The option: 1, 3, 4 or 5.
	 */
	public ItemOptionEventDecoder(int option) {
		if (option != 1 && option != 3 && option != 4 && option != 5) {
			throw new IllegalArgumentException("no item option packet for option " + option);
		}
		this.option = option;
	}

	@Override
	public ItemOptionEvent decode(GamePacket packet) {
		GamePacketReader reader = new GamePacketReader(packet);
		int interfaceId, id, slot;
		switch (option) {
			case 1 -> {
				interfaceId = (int) reader.getUnsigned(DataType.SHORT, DataOrder.LITTLE, DataTransformation.ADD);
				slot = (int) reader.getUnsigned(DataType.SHORT, DataTransformation.ADD);
				id = (int) reader.getUnsigned(DataType.SHORT, DataOrder.LITTLE);
			}
			case 3 -> {
				id = (int) reader.getUnsigned(DataType.SHORT, DataTransformation.ADD);
				slot = (int) reader.getUnsigned(DataType.SHORT, DataOrder.LITTLE, DataTransformation.ADD);
				interfaceId = (int) reader.getUnsigned(DataType.SHORT, DataOrder.LITTLE, DataTransformation.ADD);
			}
			case 4 -> {
				interfaceId = (int) reader.getUnsigned(DataType.SHORT, DataOrder.LITTLE, DataTransformation.ADD);
				slot = (int) reader.getUnsigned(DataType.SHORT, DataOrder.LITTLE);
				id = (int) reader.getUnsigned(DataType.SHORT, DataTransformation.ADD);
			}
			default -> {
				id = (int) reader.getUnsigned(DataType.SHORT, DataTransformation.ADD);
				interfaceId = (int) reader.getUnsigned(DataType.SHORT);
				slot = (int) reader.getUnsigned(DataType.SHORT, DataTransformation.ADD);
			}
		}
		return new ItemOptionEvent(option, interfaceId, id, slot);
	}

}
