package org.apollo.net.codec.update;

import org.apollo.fs.FileDescriptor;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;

/**
 * A {@link MessageToByteEncoder} for the 'on-demand' protocol.
 * @author Graham
 */
public final class UpdateEncoder extends MessageToByteEncoder<OnDemandResponse> {

	@Override
	protected void encode(ChannelHandlerContext ctx, OnDemandResponse resp, ByteBuf out) {
		FileDescriptor fileDescriptor = resp.getFileDescriptor();
		ByteBuf chunkData = resp.getChunkData();

		out.writeByte(fileDescriptor.getType() - 1);
		out.writeShort(fileDescriptor.getFile());
		out.writeShort(resp.getFileSize());
		out.writeByte(resp.getChunkId());
		out.writeBytes(chunkData, chunkData.readerIndex(), chunkData.readableBytes());
	}

}
