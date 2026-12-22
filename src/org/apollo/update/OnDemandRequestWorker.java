package org.apollo.update;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.ByteBuffer;

import org.apollo.fs.FileDescriptor;
import org.apollo.fs.IndexedFileSystem;
import org.apollo.net.codec.update.OnDemandRequest;
import org.apollo.net.codec.update.OnDemandResponse;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;

/**
 * A worker which services 'on-demand' requests.
 * @author Graham
 */
public final class OnDemandRequestWorker extends RequestWorker<OnDemandRequest, IndexedFileSystem> {

	/**
	 * The maximum length of a chunk, in bytes.
	 */
	private static final int CHUNK_LENGTH = 500;

	/**
	 * Creates the 'on-demand' request worker.
	 * @param dispatcher The dispatcher.
	 * @param fs The file system.
	 */
	public OnDemandRequestWorker(UpdateDispatcher dispatcher, IndexedFileSystem fs) {
		super(dispatcher, fs);
	}

	@Override
	protected ChannelRequest<OnDemandRequest> nextRequest(UpdateDispatcher dispatcher) throws InterruptedException {
		return dispatcher.nextOnDemandRequest();
	}

	@Override
	protected void service(IndexedFileSystem fs, Channel channel, OnDemandRequest request) throws IOException {
		FileDescriptor desc = request.getFileDescriptor();

		ByteBuffer buf = read(fs, desc);
		int length = buf.remaining();
		if (length == 0) {
			// say so: the client would wait for it, ask again and in the end
			// give up on the connection
			channel.writeAndFlush(new OnDemandResponse(desc, 0, 0, Unpooled.EMPTY_BUFFER));
			return;
		}

		for (int chunk = 0; buf.remaining() > 0; chunk++) {
			int chunkSize = buf.remaining();
			if (chunkSize > CHUNK_LENGTH) {
				chunkSize = CHUNK_LENGTH;
			}

			byte[] tmp = new byte[chunkSize];
			buf.get(tmp, 0, tmp.length);
			ByteBuf chunkData = Unpooled.wrappedBuffer(tmp);

			OnDemandResponse response = new OnDemandResponse(desc, length, chunk, chunkData);
			channel.write(response);
		}
		channel.flush();
	}

	/**
	 * Reads a file. Not every file the cache lists is in it: the 377 cache
	 * has no data for some of its music.
	 * @param fs The file system.
	 * @param desc The file.
	 * @return The file, empty if the cache does not have it.
	 * @throws IOException if it cannot be read.
	 */
	private static ByteBuffer read(IndexedFileSystem fs, FileDescriptor desc) throws IOException {
		try {
			return fs.getFile(desc);
		} catch (FileNotFoundException e) {
			return ByteBuffer.allocate(0);
		}
	}

}
