package org.apollo.net.release.r317;

import org.apollo.game.event.impl.TileGraphicEvent;
import org.apollo.game.model.Graphic;
import org.apollo.game.model.Position;
import org.apollo.net.codec.game.DataTransformation;
import org.apollo.net.codec.game.DataType;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.game.GamePacketBuilder;
import org.apollo.net.meta.PacketType;
import org.apollo.net.release.EventEncoder;

/**
 * An {@link EventEncoder} for the {@link TileGraphicEvent}: a packet 60, which
 * sets the 8 by 8 zone, holding the zone packet for a graphic (4): the tile in
 * the zone, the graphic, its height and its delay in client cycles.
 */
public final class TileGraphicEventEncoder extends EventEncoder<TileGraphicEvent> {

	/**
	 * The zone packet that plays a graphic on a tile.
	 */
	private static final int GRAPHIC = 4;

	@Override
	public GamePacket encode(TileGraphicEvent event) {
		Position region = event.getRegion();
		int localX = event.getPosition().getLocalX(region);
		int localY = event.getPosition().getLocalY(region);
		Graphic graphic = event.getGraphic();

		GamePacketBuilder builder = new GamePacketBuilder(60, PacketType.VARIABLE_SHORT);
		builder.put(DataType.BYTE, localY & ~7);
		builder.put(DataType.BYTE, DataTransformation.NEGATE, localX & ~7);

		builder.put(DataType.BYTE, GRAPHIC);
		builder.put(DataType.BYTE, (localX & 7) << 4 | localY & 7);
		builder.put(DataType.SHORT, graphic.getId());
		builder.put(DataType.BYTE, graphic.getHeight());
		builder.put(DataType.SHORT, graphic.getDelay());
		return builder.toGamePacket();
	}

}
