package org.apollo.net.codec.jaggrab;

import java.util.List;

import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageEncoder;

/**
 * A {@link MessageToMessageEncoder} for the JAGGRAB protocol.
 * @author Graham
 */
public final class JagGrabResponseEncoder extends MessageToMessageEncoder<JagGrabResponse> {

	@Override
	protected void encode(ChannelHandlerContext ctx, JagGrabResponse response, List<Object> out) {
		// the response is released after encoding, so keep the data alive
		out.add(response.getFileData().retain());
	}

}
