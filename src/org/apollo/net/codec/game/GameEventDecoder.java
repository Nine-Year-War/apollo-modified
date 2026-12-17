package org.apollo.net.codec.game;

import java.util.List;

import org.apollo.game.event.Event;
import org.apollo.net.release.EventDecoder;
import org.apollo.net.release.Release;

import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageDecoder;

/**
 * A {@link MessageToMessageDecoder} that decodes {@link GamePacket}s into
 * {@link Event}s. Packets with no registered decoder are discarded. Each
 * packet's payload is released once it has been decoded.
 * @author Graham
 */
public final class GameEventDecoder extends MessageToMessageDecoder<GamePacket> {

	/**
	 * The current release.
	 */
	private final Release release;

	/**
	 * Creates the game event decoder with the specified release.
	 * @param release The release.
	 */
	public GameEventDecoder(Release release) {
		this.release = release;
	}

	@Override
	protected void decode(ChannelHandlerContext ctx, GamePacket packet, List<Object> out) {
		EventDecoder<?> decoder = release.getEventDecoder(packet.getOpcode());
		if (decoder != null) {
			Event event = decoder.decode(packet);
			if (event != null) {
				out.add(event);
			}
		}
	}

}
