package org.apollo.net.codec.update;

import java.util.List;

import org.apollo.fs.FileDescriptor;
import org.apollo.net.codec.update.OnDemandRequest.Priority;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageDecoder;

/**
 * A {@link ByteToMessageDecoder} for the 'on-demand' protocol.
 * @author Graham
 */
public final class UpdateDecoder extends ByteToMessageDecoder {

	/**
	 * The priority of a request that asks for nothing: the client sends one
	 * every 10 seconds it has nothing to ask for, to keep the connection open.
	 */
	private static final int HEARTBEAT = 10;

	@Override
	protected void decode(ChannelHandlerContext ctx, ByteBuf buf, List<Object> out) {
		if (buf.readableBytes() >= 4) {
			int type = buf.readUnsignedByte() + 1;
			int file = buf.readUnsignedShort();
			int priority = buf.readUnsignedByte();
			if (priority == HEARTBEAT) {
				return;
			}

			FileDescriptor desc = new FileDescriptor(type, file);
			Priority p = Priority.valueOf(priority);

			out.add(new OnDemandRequest(desc, p));
		}
	}

}
