package org.apollo.net.codec.handshake;

import static org.junit.jupiter.api.Assertions.*;

import org.apollo.net.codec.login.LoginConstants;
import org.apollo.net.codec.update.OnDemandRequest;
import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;

/**
 * Tests that the {@link HandshakeDecoder} installs the codecs of the requested
 * service and hands any bytes received with the handshake on to them.
 */
public class TestHandshakeDecoder {

	/**
	 * Creates a channel with the service pipeline's decoder and a stand-in for
	 * the network handler (which the decoder positions codecs around).
	 * @return The channel.
	 */
	private static EmbeddedChannel createChannel() {
		EmbeddedChannel channel = new EmbeddedChannel();
		channel.pipeline().addLast("handshakeDecoder", new HandshakeDecoder(null));
		channel.pipeline().addLast("handler", new ChannelInboundHandlerAdapter());
		return channel;
	}

	/**
	 * Tests the game service: the username hash sent in the same read as the
	 * handshake must reach the login decoder, which answers with the server
	 * seed.
	 */
	@Test
	public void testGameHandshakeForwardsBytes() {
		EmbeddedChannel channel = createChannel();
		channel.writeInbound(Unpooled.wrappedBuffer(new byte[] { HandshakeConstants.SERVICE_GAME, 42 }));

		HandshakeMessage message = channel.readInbound();
		assertEquals(HandshakeConstants.SERVICE_GAME, message.getServiceId());
		assertNull(channel.pipeline().get("handshakeDecoder"));
		assertNotNull(channel.pipeline().get("loginDecoder"));
		assertNotNull(channel.pipeline().get("loginEncoder"));

		ByteBuf response = channel.readOutbound();
		assertNotNull(response, "the login decoder should have answered the username hash");
		assertEquals(17, response.readableBytes());
		assertEquals(LoginConstants.STATUS_EXCHANGE_DATA, response.readUnsignedByte());
		response.release();

		channel.finishAndReleaseAll();
	}

	/**
	 * Tests the update service: an 'on-demand' request sent in the same read
	 * as the handshake must be decoded.
	 */
	@Test
	public void testUpdateHandshakeForwardsBytes() {
		EmbeddedChannel channel = createChannel();
		channel.writeInbound(Unpooled.wrappedBuffer(new byte[] { HandshakeConstants.SERVICE_UPDATE, 0, 0, 5, 1 }));

		HandshakeMessage message = channel.readInbound();
		assertEquals(HandshakeConstants.SERVICE_UPDATE, message.getServiceId());

		OnDemandRequest request = channel.readInbound();
		assertNotNull(request, "the on-demand request should have been decoded");
		assertEquals(1, request.getFileDescriptor().getType());
		assertEquals(5, request.getFileDescriptor().getFile());

		ByteBuf ack = channel.readOutbound();
		assertEquals(8, ack.readableBytes());
		assertEquals(0, ack.readLong());
		ack.release();

		channel.finishAndReleaseAll();
	}

}
