package org.apollo.net.codec.jaggrab;

import java.util.List;

import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.CorruptedFrameException;
import io.netty.handler.codec.MessageToMessageDecoder;

/**
 * A {@link MessageToMessageDecoder} for the JAGGRAB protocol.
 * @author Graham
 */
public final class JagGrabRequestDecoder extends MessageToMessageDecoder<String> {

	@Override
	protected void decode(ChannelHandlerContext ctx, String request, List<Object> out) {
		if (!request.startsWith("JAGGRAB /")) {
			throw new CorruptedFrameException("corrupted request line");
		}
		out.add(new JagGrabRequest(request.substring(8).trim()));
	}

}
