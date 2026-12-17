package org.apollo.net.codec.handshake;

import java.util.List;

import org.apollo.net.codec.login.LoginDecoder;
import org.apollo.net.codec.login.LoginEncoder;
import org.apollo.net.codec.update.UpdateDecoder;
import org.apollo.net.codec.update.UpdateEncoder;
import org.apollo.security.RsaKey;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.handler.codec.ByteToMessageDecoder;

/**
 * A {@link ByteToMessageDecoder} which decodes the handshake and makes changes
 * to the pipeline as appropriate for the selected service. It then removes
 * itself, and Netty passes any bytes the client has already sent on to the
 * newly installed decoder.
 * @author Graham
 */
public final class HandshakeDecoder extends ByteToMessageDecoder {

	/**
	 * The key used to decrypt login requests, or {@code null}.
	 */
	private final RsaKey rsaKey;

	/**
	 * Creates the handshake decoder.
	 * @param rsaKey The key used to decrypt login requests, or {@code null} if
	 * clients send them unencrypted.
	 */
	public HandshakeDecoder(RsaKey rsaKey) {
		this.rsaKey = rsaKey;
	}

	@Override
	protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
		if (!in.isReadable()) {
			return;
		}

		int id = in.readUnsignedByte();
		ChannelPipeline pipeline = ctx.pipeline();

		switch (id) {
		case HandshakeConstants.SERVICE_GAME:
			pipeline.addFirst("loginEncoder", new LoginEncoder());
			pipeline.addBefore("handler", "loginDecoder", new LoginDecoder(rsaKey));
			break;
		case HandshakeConstants.SERVICE_UPDATE:
			pipeline.addFirst("updateEncoder", new UpdateEncoder());
			pipeline.addBefore("handler", "updateDecoder", new UpdateDecoder());
			ctx.channel().writeAndFlush(Unpooled.wrappedBuffer(new byte[8])); // TODO should it be here?
			break;
		default:
			throw new IllegalStateException("Invalid service id: " + id);
		}

		out.add(new HandshakeMessage(id));
		pipeline.remove(this);
	}

}
