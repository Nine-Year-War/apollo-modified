package org.apollo.net;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;

/**
 * Tests {@link AddressLimits}, and the {@link AddressLimitHandler} that holds
 * connections to them.
 */
@Timeout(30)
public final class TestAddressLimits {

	/**
	 * How many connections one address may have.
	 */
	private static final int LIMIT = 5;

	/**
	 * How many it may make in a minute.
	 */
	private static final int A_MINUTE = LIMIT * AddressLimits.CONNECTIONS_PER_MINUTE;

	/**
	 * The time, in nanoseconds.
	 */
	private long now = Long.MAX_VALUE - 5; // nanoTime() may do this

	/**
	 * The limits.
	 */
	private final AddressLimits limits = new AddressLimits(LIMIT, () -> now);

	/**
	 * Gets an address.
	 * @param address The address, written out.
	 * @return The address.
	 */
	private static InetAddress address(String address) {
		try {
			return InetAddress.getByName(address);
		} catch (UnknownHostException e) {
			throw new IllegalArgumentException(e);
		}
	}

	/**
	 * Tests connections open at once, from one address and from another.
	 */
	@Test
	public void testAtOnce() {
		InetAddress here = address("192.0.2.1"), there = address("192.0.2.2");
		for (int i = 0; i < LIMIT; i++) {
			assertTrue(limits.connect(here));
		}
		assertFalse(limits.connect(here));
		assertFalse(limits.connect(here));
		assertTrue(limits.connect(there), "it is nobody else's fault");

		limits.disconnect(here);
		assertTrue(limits.connect(here), "one has gone");
		assertFalse(limits.connect(here), "only one");

		now += TimeUnit.MINUTES.toNanos(5);
		assertFalse(limits.connect(here), "they are still open");
	}

	/**
	 * Tests connections made one after another.
	 */
	@Test
	public void testAMinute() {
		InetAddress here = address("192.0.2.1");
		for (int i = 0; i < A_MINUTE; i++) {
			assertTrue(limits.connect(here));
			limits.disconnect(here);
		}
		assertFalse(limits.connect(here));
		assertTrue(limits.connect(address("192.0.2.2")));

		now += TimeUnit.SECONDS.toNanos(59);
		assertFalse(limits.connect(here));
		now += TimeUnit.SECONDS.toNanos(1);
		assertTrue(limits.connect(here));
	}

	/**
	 * Tests wrong passwords.
	 */
	@Test
	public void testFailedLogins() {
		InetAddress here = address("192.0.2.1");
		for (int i = 0; i < AddressLimits.FAILED_LOGINS; i++) {
			assertTrue(limits.mayLogIn(here));
			limits.loginFailed(here);
		}
		assertFalse(limits.mayLogIn(here));
		assertTrue(limits.mayLogIn(address("192.0.2.2")));
		assertTrue(limits.connect(here), "files are still theirs to load");

		now += TimeUnit.SECONDS.toNanos(60);
		assertTrue(limits.mayLogIn(here));
	}

	/**
	 * Tests IPv6 addresses: whoever has one has at least as many as share its
	 * first half, so those count as one.
	 */
	@Test
	public void testLongAddresses() {
		for (int i = 0; i < LIMIT; i++) {
			assertTrue(limits.connect(address("2001:db8:0:1::" + i)));
		}
		assertFalse(limits.connect(address("2001:db8:0:1:ffff::")));
		assertTrue(limits.connect(address("2001:db8:0:2::")));
		assertTrue(limits.connect(address("::ffff:192.0.2.1")), "an IPv4 address, in full");
	}

	/**
	 * Tests having no limits.
	 */
	@Test
	public void testNoLimits() {
		AddressLimits none = new AddressLimits(0, () -> now);
		InetAddress here = address("192.0.2.1");
		for (int i = 0; i < 10_000; i++) {
			assertTrue(none.connect(here));
			none.loginFailed(here);
			assertTrue(none.mayLogIn(here));
		}
	}

	/**
	 * Tests that nothing is remembered of an address with no connections once
	 * the minute is over: there are a great many addresses.
	 */
	@Test
	public void testForgetting() {
		for (int i = 0; i < 10_000; i++) {
			InetAddress address = address("10.0." + (i >> 8) + "." + (i & 0xFF));
			limits.connect(address);
			limits.loginFailed(address);
			limits.disconnect(address);
		}
		for (int i = 0; i < A_MINUTE + 1; i++) { // one that is refused
			if (limits.connect(address("10.1.0.0"))) {
				limits.disconnect(address("10.1.0.0"));
			}
		}
		assertTrue(limits.size() > 0);
		now += TimeUnit.MINUTES.toNanos(1);
		limits.mayLogIn(address("192.0.2.1"));
		assertEquals(0, limits.size());
	}

	/**
	 * Tests connections to a listener: those over the limit are closed before
	 * anything is done for them, and closing one makes room for another.
	 * @throws Exception if a socket fails.
	 */
	@Test
	public void testListener() throws Exception {
		AtomicInteger served = new AtomicInteger();
		EventLoopGroup threads = new MultiThreadIoEventLoopGroup(2, NioIoHandler.newFactory());
		Channel listener = new ServerBootstrap().group(threads).channel(NioServerSocketChannel.class)
				.handler(new AddressLimitHandler(limits)).childHandler(new ChannelInitializer<SocketChannel>() {

					@Override
					protected void initChannel(SocketChannel channel) {
						channel.pipeline().addLast(new ChannelInboundHandlerAdapter() {

							@Override
							public void channelActive(ChannelHandlerContext ctx) {
								served.incrementAndGet();
								ctx.writeAndFlush(ctx.alloc().buffer().writeByte(7));
							}

						});
					}

				}).bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0)).sync().channel();
		List<Socket> sockets = new ArrayList<>();
		try {
			for (int i = 0; i < LIMIT; i++) {
				Socket socket = connect(listener);
				assertEquals(7, socket.getInputStream().read());
				sockets.add(socket);
			}
			for (int i = 0; i < 3; i++) {
				try (Socket refused = connect(listener)) {
					assertEquals(-1, read(refused));
				}
			}
			assertEquals(LIMIT, served.get());

			sockets.removeFirst().close();
			assertDoesNotThrow(() -> {
				while (true) { // the server notices in a moment
					Socket socket = connect(listener);
					sockets.add(socket);
					if (read(socket) == 7) {
						return;
					}
					now += TimeUnit.MINUTES.toNanos(1); // however often this has to try
					Thread.sleep(10);
				}
			});
		} finally {
			for (Socket socket : sockets) {
				socket.close();
			}
			listener.close().sync();
			threads.shutdownGracefully();
		}
	}

	/**
	 * Connects to a listener.
	 * @param listener The listener.
	 * @return The socket.
	 * @throws IOException if it fails.
	 */
	private static Socket connect(Channel listener) throws IOException {
		InetSocketAddress address = (InetSocketAddress) listener.localAddress();
		return new Socket(address.getAddress(), address.getPort());
	}

	/**
	 * Reads a byte.
	 * @param socket The socket.
	 * @return The byte, or -1 if the other end has closed the connection.
	 * @throws IOException if it fails.
	 */
	private static int read(Socket socket) throws IOException {
		try {
			return socket.getInputStream().read();
		} catch (SocketException e) {
			return -1; // the same, put differently
		}
	}

}
