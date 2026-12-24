package org.apollo;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.zip.CRC32;

import org.apollo.fs.FileDescriptor;
import org.apollo.fs.IndexedFileSystem;
import org.apollo.net.codec.jaggrab.JagGrabRequest;
import org.apollo.net.codec.jaggrab.JagGrabResponse;
import org.apollo.net.codec.update.OnDemandRequest;
import org.apollo.net.codec.update.OnDemandRequest.Priority;
import org.apollo.net.codec.update.OnDemandResponse;
import org.apollo.net.release.r317.Release317;
import org.apollo.update.UpdateService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.DefaultHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpVersion;

/**
 * Asks the update server for files of the 377 cache in each of the three ways
 * clients do. Skipped without the cache.
 */
@Timeout(30)
public final class TestUpdateServer {

	/**
	 * The cache.
	 */
	private static final File CACHE = new File("data/fs/377");

	/**
	 * The update service, with its worker threads.
	 */
	private static UpdateService service;

	/**
	 * The cache, to compare with.
	 */
	private static IndexedFileSystem fs;

	/**
	 * What the workers have written.
	 */
	private final BlockingQueue<Object> written = new LinkedBlockingQueue<>();

	/**
	 * The client's channel.
	 */
	private final EmbeddedChannel channel = connect();

	/**
	 * Connects a client.
	 * @return Its channel.
	 */
	private EmbeddedChannel connect() {
		return new EmbeddedChannel(new ChannelOutboundHandlerAdapter() {

			@Override
			public void write(ChannelHandlerContext ctx, Object message, ChannelPromise promise) {
				written.add(message);
				promise.trySuccess();
			}

		});
	}

	/**
	 * Starts the update service.
	 * @throws Exception if the cache cannot be opened.
	 */
	@BeforeAll
	public static void start() throws Exception {
		Assumptions.assumeTrue(CACHE.isDirectory(), "the 377 cache is not in data/fs/377");
		fs = new IndexedFileSystem(CACHE, true);
		service = new UpdateService();
		new ServerContext(new Release317(), new ServerConfig(317, 377, 1, 2, 3, 0, null), new ServiceManager(service));
		service.start();
	}

	/**
	 * Stops it.
	 * @throws Exception if the cache cannot be closed.
	 */
	@AfterAll
	public static void stop() throws Exception {
		if (service != null) {
			service.stop();
			fs.close();
		}
	}

	/**
	 * Tests an on-demand file, which comes in chunks of 500 bytes.
	 * @throws Exception if the cache cannot be read.
	 */
	@Test
	public void testOnDemand() throws Exception {
		FileDescriptor file = new FileDescriptor(4, 100);
		byte[] expected = bytes(fs.getFile(file));
		service.getDispatcher().dispatch(channel, new OnDemandRequest(file, Priority.HIGH));

		byte[] received = new byte[expected.length];
		int position = 0;
		for (int chunk = 0; position < expected.length; chunk++) {
			OnDemandResponse response = (OnDemandResponse) written.take();
			assertSame(file, response.getFileDescriptor());
			assertEquals(expected.length, response.getFileSize());
			assertEquals(chunk, response.getChunkId());
			int length = response.getChunkData().readableBytes();
			assertEquals(Math.min(500, expected.length - position), length);
			response.getChunkData().readBytes(received, position, length);
			position += length;
		}
		assertArrayEquals(expected, received);
	}

	/**
	 * Tests files the cache does not have: one its version list names, and one
	 * past the end of the index. The client is told so, and stays connected.
	 * @throws Exception if the thread is interrupted.
	 */
	@Test
	public void testMissingFiles() throws Exception {
		for (FileDescriptor file : new FileDescriptor[] { new FileDescriptor(3, 401), new FileDescriptor(4, 60000) }) {
			service.getDispatcher().dispatch(channel, new OnDemandRequest(file, Priority.LOW));
			OnDemandResponse response = (OnDemandResponse) written.take();
			assertSame(file, response.getFileDescriptor());
			assertEquals(0, response.getFileSize());
			assertEquals(0, response.getChunkData().readableBytes());
		}
		assertTrue(channel.isOpen());
	}

	/**
	 * Tests an archive over JAGGRAB, and the CRC table a client checks its
	 * archives with over HTTP.
	 * @throws Exception if the cache cannot be read.
	 */
	@Test
	public void testArchives() throws Exception {
		service.getDispatcher().dispatch(channel, new JagGrabRequest("/config12345"));
		byte[] config = bytes(((JagGrabResponse) written.take()).getFileData());
		assertArrayEquals(bytes(fs.getFile(0, 2)), config);

		FullHttpResponse response = get("/crc12345");
		assertEquals(200, response.status().code());
		CRC32 crc = new CRC32();
		crc.update(config);
		assertEquals((int) crc.getValue(), response.content().getInt(2 * 4));
	}

	/**
	 * Tests that HTTP serves nothing outside its own folder.
	 * @throws Exception if the thread is interrupted.
	 */
	@Test
	public void testHttpStaysInItsFolder() throws Exception {
		for (String path : new String[] { "/nothing.html", "/../server.properties", "/../../pom.xml", "/a/../../login.xml", "/%2e%2e/server.properties" }) {
			assertEquals(404, get(path).status().code(), path);
		}
	}

	/**
	 * Gets a page.
	 * @param path The path.
	 * @return The response.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	private FullHttpResponse get(String path) throws InterruptedException {
		service.getDispatcher().dispatch(connect(), new DefaultHttpRequest(HttpVersion.HTTP_1_1, HttpMethod.GET, path));
		return (FullHttpResponse) written.take();
	}

	/**
	 * Gets a buffer's bytes.
	 * @param buffer The buffer.
	 * @return The bytes.
	 */
	private static byte[] bytes(ByteBuffer buffer) {
		byte[] bytes = new byte[buffer.remaining()];
		buffer.get(bytes);
		return bytes;
	}

	/**
	 * Gets a buffer's bytes.
	 * @param buffer The buffer.
	 * @return The bytes.
	 */
	private static byte[] bytes(ByteBuf buffer) {
		byte[] bytes = new byte[buffer.readableBytes()];
		buffer.readBytes(bytes);
		return bytes;
	}

}
