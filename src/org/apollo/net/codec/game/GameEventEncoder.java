package org.apollo.net.codec.game;

import java.util.List;

import org.apollo.game.event.Event;
import org.apollo.net.release.EventEncoder;
import org.apollo.net.release.Release;

import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageEncoder;

/**
 * A {@link MessageToMessageEncoder} which encodes {@link Event}s into
 * {@link GamePacket}s.
 * <p>
 * Game sessions encode their events with {@link #encode(Release, Event)} on the
 * game thread before writing them; this handler covers any event written to
 * the channel directly.
 * @author Graham
 */
public final class GameEventEncoder extends MessageToMessageEncoder<Event> {

	/**
	 * Encodes an event with the release's encoder for that event type.
	 * @param release The release.
	 * @param event The event.
	 * @return The packet, or {@code null} if the release has no encoder for
	 * the event.
	 */
	public static GamePacket encode(Release release, Event event) {
		@SuppressWarnings("unchecked")
		EventEncoder<Event> encoder = (EventEncoder<Event>) release.getEventEncoder(event.getClass());
		return encoder == null ? null : encoder.encode(event);
	}

	/**
	 * The current release.
	 */
	private final Release release;

	/**
	 * Creates the game event encoder with the specified release.
	 * @param release The release.
	 */
	public GameEventEncoder(Release release) {
		this.release = release;
	}

	@Override
	protected void encode(ChannelHandlerContext ctx, Event event, List<Object> out) {
		GamePacket packet = encode(release, event);
		// an encoder must produce output: write nothing for unsupported events
		out.add(packet == null ? Unpooled.EMPTY_BUFFER : packet);
	}

}
