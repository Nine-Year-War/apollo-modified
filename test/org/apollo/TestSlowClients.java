package org.apollo;

import static org.junit.jupiter.api.Assertions.*;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.apollo.fs.FileDescriptor;
import org.apollo.fs.IndexedFileSystem;
import org.apollo.net.ApolloHandler;
import org.apollo.net.DeadlineHandler;
import org.apollo.net.HttpChannelInitializer;
import org.apollo.net.JagGrabChannelInitializer;
import org.apollo.net.NetworkConstants;
import org.apollo.net.ServiceChannelInitializer;
import org.apollo.net.SlowClientHandler;
import org.apollo.net.codec.update.OnDemandRequest;
import org.apollo.net.release.r317.Release317;
import org.apollo.update.UpdateService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOutboundBuffer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;

/**
 * Tests clients that do not read what they are sent, over real connections to
 * the pipelines the server uses. What they leave unread waits in memory all
 * connections share, so they must be cut off before it runs out; those that
 * are only slow must not be. Skipped without the 377 cache.
 */
@Timeout(30)
public final class TestSlowClients {

	/**
	 * The cache.
	 */
	private static final File CACHE = new File("data/fs/377");

	/**
	 * The largest file clients ask for as they need it, by the type they know
	 * it by (one less than the cache's index) and its number.
	 */
	private static final int LARGE_TYPE = 2, LARGE_FILE = 384;

	/**
	 * How many files a client has on the way at most: ten it needs, and ten it
	 * may come to need.
	 */
	private static final int FILES_AT_ONCE = 20;

	/**
	 * The network threads.
	 */
	private static final EventLoopGroup threads = new MultiThreadIoEventLoopGroup(2, NioIoHandler.newFactory());

	/**
	 * The server's services.
	 */
	private static ServerContext context;

	/**
	 * The update service.
	 */
	private static UpdateService service;

	/**
	 * The listeners: the game's and on-demand files', JAGGRAB's and HTTP's.
	 */
	private static Channel game, jagGrab, http;

	/**
	 * The size of the large file, and of the largest archive.
	 */
	private static int largeSize, archiveSize;

	/**
	 * Starts the update service and listens.
	 * @throws Exception if the cache cannot be read.
	 */
	@BeforeAll
	public static void start() throws Exception {
		Assumptions.assumeTrue(CACHE.isDirectory(), "the 377 cache is not in data/fs/377");
		try (IndexedFileSystem fs = new IndexedFileSystem(CACHE, true)) {
			largeSize = fs.getFile(LARGE_TYPE + 1, LARGE_FILE).remaining();
			archiveSize = fs.getFile(0, 2).remaining();
		}
		service = new UpdateService();
		context = new ServerContext(new Release317(), new ServerConfig(317, 377, 1, 2, 3, 0, null), new ServiceManager(service));
		service.start();
		ApolloHandler handler = new ApolloHandler(context);
		game = listen(new ServiceChannelInitializer(handler, null, NetworkConstants.LOGIN_TIME));
		jagGrab = listen(new JagGrabChannelInitializer(handler, NetworkConstants.FILE_TIME));
		http = listen(new HttpChannelInitializer(handler, NetworkConstants.FILE_TIME));
	}

	/**
	 * Listens on any free port of this computer only.
	 * @param initializer The pipeline.
	 * @return The listener.
	 */
	private static Channel listen(ChannelInitializer<SocketChannel> initializer) {
		return new ServerBootstrap().group(threads).channel(NioServerSocketChannel.class).childHandler(initializer)
				.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0)).syncUninterruptibly().channel();
	}

	/**
	 * Stops it all.
	 */
	@AfterAll
	public static void stop() {
		if (service != null) {
			service.stop();
		}
		threads.shutdownGracefully();
	}

	/**
	 * Connects.
	 * @param listener The listener.
	 * @return The connection.
	 * @throws IOException if it cannot be made.
	 */
	private static Socket connect(Channel listener) throws IOException {
		Socket socket = new Socket();
		socket.setReceiveBufferSize(8192);
		socket.connect(listener.localAddress());
		return socket;
	}

	/**
	 * Connects for on-demand files.
	 * @return The connection.
	 * @throws IOException if it cannot be made.
	 */
	private static Socket connectOnDemand() throws IOException {
		Socket socket = connect(game);
		socket.getOutputStream().write(15);
		new DataInputStream(socket.getInputStream()).readFully(new byte[8]);
		return socket;
	}

	/**
	 * Asks for the large file a number of times.
	 * @param socket The connection.
	 * @param times How many.
	 * @throws IOException if the connection is closed.
	 */
	private static void ask(Socket socket, int times) throws IOException {
		byte[] requests = new byte[times * 4];
		for (int i = 0; i < requests.length; i += 4) {
			requests[i] = LARGE_TYPE;
			requests[i + 1] = (byte) (LARGE_FILE >> 8);
			requests[i + 2] = (byte) LARGE_FILE;
			requests[i + 3] = 2; // urgent
		}
		socket.getOutputStream().write(requests);
	}

	/**
	 * Reads the large file a number of times.
	 * @param socket The connection.
	 * @param times How many.
	 * @throws IOException if the connection is closed.
	 */
	private static void read(Socket socket, int times) throws IOException {
		DataInputStream in = new DataInputStream(socket.getInputStream());
		int expected = times * largeSize;
		while (expected > 0) {
			assertEquals(LARGE_TYPE, in.readUnsignedByte());
			assertEquals(LARGE_FILE, in.readUnsignedShort());
			assertEquals(largeSize, in.readUnsignedShort());
			int length = Math.min(500, largeSize - in.readUnsignedByte() * 500);
			in.readFully(new byte[length]);
			expected -= length;
		}
	}

	/**
	 * Gets how much the server keeps in memory for a client, because it has
	 * not been able to send it.
	 * @param socket The client's end of the connection.
	 * @return The number of bytes, 0 if the server has closed the connection.
	 */
	private static long unsent(Socket socket) {
		Channel channel = serverEnd(socket);
		ChannelOutboundBuffer buffer = channel == null ? null : channel.unsafe().outboundBuffer();
		return buffer == null ? 0 : buffer.totalPendingWriteBytes();
	}

	/**
	 * Gets the server's end of a connection.
	 * @param socket The client's end.
	 * @return The channel, or {@code null} if the server has closed it.
	 */
	private static Channel serverEnd(Socket socket) {
		for (Channel channel : context.getChannelGroup()) {
			if (socket.getLocalSocketAddress().equals(channel.remoteAddress())) {
				return channel;
			}
		}
		return null;
	}

	/**
	 * Tests a client that asks for files over and over, and reads none: it is
	 * cut off before much is kept for it, whilst others are served as ever.
	 * @throws Exception if the thread is interrupted, or the others are not
	 * served.
	 */
	@Test
	public void testNeverReading() throws Exception {
		try (Socket greedy = connectOnDemand(); Socket other = connectOnDemand()) {
			assertThrows(SocketException.class, () -> {
				while (true) {
					ask(greedy, 100);
					ask(other, 1);
					read(other, 1);
					long unsent = unsent(greedy);
					assertTrue(unsent < 2 * NetworkConstants.MAXIMUM_UNSENT, unsent + " bytes are kept for it");
				}
			});
			ask(other, FILES_AT_ONCE);
			read(other, FILES_AT_ONCE);
		}
	}

	/**
	 * Tests a client that floods the server with requests in one go, more than
	 * wait for everyone together: nobody else is turned away for it.
	 * @throws Exception if the others are not served.
	 */
	@Test
	public void testFlood() throws Exception {
		try (Socket greedy = connectOnDemand(); Socket other = connectOnDemand()) {
			Thread flood = Thread.startVirtualThread(() -> {
				try {
					for (int i = 0; i < 100; i++) {
						ask(greedy, 1000);
					}
				} catch (IOException e) {
					// it has been cut off
				}
			});
			for (int i = 0; i < 50; i++) {
				ask(other, FILES_AT_ONCE);
				read(other, FILES_AT_ONCE);
			}
			flood.join();
		}
	}

	/**
	 * Tests a client that asks for as much as the real one does at once, then
	 * reads nothing for a while: it gets everything.
	 * @throws Exception if it does not.
	 */
	@Test
	public void testSlow() throws Exception {
		try (Socket slow = connectOnDemand()) {
			ask(slow, FILES_AT_ONCE);
			Thread.sleep(300);
			read(slow, FILES_AT_ONCE);
			ask(slow, 1);
			read(slow, 1);
		}
	}

	/**
	 * Tests asking for an archive many times on one JAGGRAB connection, and on
	 * one HTTP connection, and reading none for a while. Each connection is
	 * for one file, so no more than that is kept for it.
	 * @throws Exception if a connection fails.
	 */
	@Test
	public void testOneFileAConnection() throws Exception {
		assertEquals(archiveSize, askRepeatedly(jagGrab, "JAGGRAB /config\n\n"));
		long page = askRepeatedly(http, "GET /config HTTP/1.1\r\nHost: localhost\r\n\r\n");
		assertTrue(page > archiveSize && page < archiveSize + 1000, "one page, with its headers: " + page);
	}

	/**
	 * Sends a request fifty times at once, checks what is kept for the
	 * connection whilst nothing is read, and then reads until it closes.
	 * @param listener The listener.
	 * @param request The request.
	 * @return How many bytes came.
	 * @throws Exception if the connection fails.
	 */
	private static long askRepeatedly(Channel listener, String request) throws Exception {
		try (Socket socket = connect(listener)) {
			socket.getOutputStream().write(request.repeat(50).getBytes(StandardCharsets.US_ASCII));
			for (int i = 0; i < 50; i++) {
				Thread.sleep(10);
				long unsent = unsent(socket);
				assertTrue(unsent < archiveSize + 1000, unsent + " bytes are kept for it");
			}
			return readAll(socket);
		}
	}

	/**
	 * Reads until the server closes a connection.
	 * @param socket The connection.
	 * @return How many bytes came.
	 * @throws IOException if the connection fails.
	 */
	private static long readAll(Socket socket) throws IOException {
		long read = 0;
		byte[] buffer = new byte[8192];
		for (int length; (length = socket.getInputStream().read(buffer)) != -1;) {
			read += length;
		}
		return read;
	}

	/**
	 * Tests a deadline: a client that has not got where it was going is cut
	 * off when it is over, however busy it keeps the connection, and one that
	 * has is not.
	 */
	@Test
	public void testDeadline() {
		EmbeddedChannel late = new EmbeddedChannel(new DeadlineHandler(30, channel -> false));
		EmbeddedChannel inTime = new EmbeddedChannel(new DeadlineHandler(30, Channel::isOpen));
		for (EmbeddedChannel channel : List.of(late, inTime)) {
			for (int second = 0; second < 29; second++) {
				channel.advanceTimeBy(1, TimeUnit.SECONDS);
				channel.runScheduledPendingTasks();
				channel.writeInbound("still here");
			}
			assertTrue(channel.isOpen());
			channel.advanceTimeBy(2, TimeUnit.SECONDS);
			channel.runScheduledPendingTasks();
		}
		assertFalse(late.isOpen());
		assertTrue(inTime.isOpen());

		EmbeddedChannel gone = new EmbeddedChannel(new DeadlineHandler(30, channel -> false));
		gone.pipeline().fireChannelInactive(); // closing it would have the embedded channel itself forget what it had to do
		assertEquals(-1, gone.runScheduledPendingTasks(), "nothing is left to do for one that has gone");
	}

	/**
	 * Tests who has a deadline, by keeping connections busy until it is over
	 * and seeing which are cut off: those that have not said what they want,
	 * those still logging in, and those there for one file. A client loading
	 * files stays, as it does for as long as its player plays.
	 * @throws Exception if a socket fails.
	 */
	@Test
	public void testWhoHasADeadline() throws Exception {
		ApolloHandler handler = new ApolloHandler(context);
		Channel service = listen(new ServiceChannelInitializer(handler, null, 1));
		Map<String, Channel> listeners = Map.of("silent", service, "logging in", service, "loading files", service,
				"JAGGRAB", listen(new JagGrabChannelInitializer(handler, 1)), "HTTP", listen(new HttpChannelInitializer(handler, 1)));
		Map<String, byte[]> greetings = Map.of("silent", new byte[0], "logging in", new byte[] { 14, 0 }, "loading files", new byte[] { 15 },
				"JAGGRAB", new byte[] { 'J' }, "HTTP", new byte[] { 'G' });
		// what each can go on sending without ever getting anywhere
		Map<String, byte[]> chatter = Map.of("silent", new byte[0], "logging in", new byte[0], "loading files", new byte[] { 0, 0, 0, 10 },
				"JAGGRAB", new byte[] { 'x' }, "HTTP", new byte[] { 'x' });

		Map<String, Socket> sockets = new TreeMap<>();
		try {
			for (String who : listeners.keySet()) {
				Socket socket = connect(listeners.get(who));
				socket.getOutputStream().write(greetings.get(who));
				sockets.put(who, socket);
			}
			long connected = System.nanoTime();
			Map<String, Channel> ends = new TreeMap<>();
			while (ends.size() < sockets.size()) {
				sockets.forEach((who, socket) -> ends.computeIfAbsent(who, missing -> serverEnd(socket)));
			}
			while (System.nanoTime() - connected < 700_000_000L) {
				for (String who : sockets.keySet()) {
					sockets.get(who).getOutputStream().write(chatter.get(who));
					assertTrue(ends.get(who).isOpen(), who + " has time left");
				}
				Thread.sleep(50);
			}
			while (System.nanoTime() - connected < 1_500_000_000L) {
				Thread.sleep(50);
			}
			ends.forEach((who, end) -> assertEquals(who.equals("loading files"), end.isOpen(), who));
		} finally {
			for (Socket socket : sockets.values()) {
				socket.close();
			}
			for (Channel listener : Set.copyOf(listeners.values())) {
				listener.close().sync();
			}
		}
	}

	/**
	 * Tests the limit itself: what has been sent does not count, and going
	 * past it closes the connection and lets go of everything unsent.
	 */
	@Test
	public void testLimit() {
		EmbeddedChannel channel = new EmbeddedChannel(new SlowClientHandler(1000));
		for (int i = 0; i < 20; i++) {
			channel.write(Unpooled.buffer().writeZero(700));
			channel.flush();
		}
		assertTrue(channel.isOpen(), "all of it was sent");

		var unsent = Unpooled.buffer().writeZero(600);
		channel.write(unsent);
		assertTrue(channel.isOpen());
		channel.write(Unpooled.buffer().writeZero(600));
		assertFalse(channel.isOpen());
		assertEquals(0, unsent.refCnt(), "nothing unsent is kept");
		channel.releaseOutbound();
	}

	/**
	 * Tests files served faster than the connection's own thread deals with
	 * them, as when the computer is busy: no more are served once enough are
	 * lined up.
	 * @throws Exception if a connection fails.
	 */
	@Test
	public void testLinedUp() throws Exception {
		try (Socket greedy = connectOnDemand(); Socket other = connectOnDemand()) {
			Channel channel = serverEnd(greedy);
			CountDownLatch linedUp = new CountDownLatch(1);
			channel.eventLoop().execute(() -> {
				try {
					linedUp.await();
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			});
			try {
				OnDemandRequest request = new OnDemandRequest(new FileDescriptor(LARGE_TYPE + 1, LARGE_FILE), OnDemandRequest.Priority.HIGH);
				for (int i = 0; i < 1000; i++) {
					service.getDispatcher().dispatch(channel, request);
				}
				ask(other, 1); // served after those
				read(other, 1);
				long unsent = unsent(greedy), atOnce = Runtime.getRuntime().availableProcessors() * 2L * largeSize;
				assertTrue(unsent > NetworkConstants.MAXIMUM_UNSENT, unsent + " bytes are lined up");
				assertTrue(unsent < NetworkConstants.MAXIMUM_UNSENT + atOnce, unsent + " bytes are lined up");
			} finally {
				linedUp.countDown();
			}
			assertTrue(readAll(greedy) < 2 * NetworkConstants.MAXIMUM_UNSENT, "it is cut off");
		}
	}

}
