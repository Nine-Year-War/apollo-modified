package org.apollo;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;

import org.apollo.game.GameService;
import org.apollo.game.event.Event;
import org.apollo.game.model.Player;
import org.apollo.game.model.World;
import org.apollo.net.ApolloHandler;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.codec.login.LoginConstants;
import org.apollo.net.codec.login.LoginEncoder;
import org.apollo.net.codec.login.LoginRequest;
import org.apollo.net.codec.login.LoginResponse;
import org.apollo.net.session.LoginSession;
import org.apollo.security.IsaacRandomPair;
import org.apollo.security.PlayerCredentials;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import net.burtleburtle.bob.rand.IsaacRandom;

/**
 * A client whose connection is in memory. It logs in through the real login
 * session, and what it sends and is sent skips only the ciphers.
 */
final class EmbeddedClient {

	/**
	 * The opcode of a chat box message.
	 */
	private static final int SERVER_MESSAGE = 253;

	/**
	 * The services.
	 */
	private final ServerContext context;

	/**
	 * The name it logs in with.
	 */
	private final String name;

	/**
	 * The answers to its login.
	 */
	private final BlockingQueue<Integer> answers = new LinkedBlockingQueue<>();

	/**
	 * The chat box messages it has been sent.
	 */
	private final List<String> messages = new CopyOnWriteArrayList<>();

	/**
	 * The channel.
	 */
	private final EmbeddedChannel channel = new EmbeddedChannel();

	/**
	 * Connects and asks to log in, with the password "password".
	 * @param context The services.
	 * @param name The name.
	 */
	EmbeddedClient(ServerContext context, String name) {
		this(context, name, "password");
	}

	/**
	 * Connects and asks to log in.
	 * @param context The services.
	 * @param name The name.
	 * @param password The password.
	 */
	EmbeddedClient(ServerContext context, String name, String password) {
		this(context, name, password, false);
	}

	/**
	 * Connects and asks to log in.
	 * @param context The services.
	 * @param name The name.
	 * @param password The password.
	 * @param reconnecting Whether it does so by itself, having lost its
	 * connection.
	 */
	EmbeddedClient(ServerContext context, String name, String password, boolean reconnecting) {
		this.context = context;
		this.name = name;
		channel.pipeline().addLast("loginEncoder", new LoginEncoder());
		channel.pipeline().addLast("loginDecoder", new ChannelInboundHandlerAdapter());
		channel.pipeline().addLast("client", new ChannelOutboundHandlerAdapter() {

			@Override
			public void write(ChannelHandlerContext ctx, Object message, ChannelPromise promise) {
				receive(message);
				ReferenceCountUtil.release(message);
				promise.trySuccess();
			}

		});
		channel.pipeline().addLast("handler", new ApolloHandler(context));
		channel.attr(ApolloHandler.SESSION_KEY).set(new LoginSession(channel, context));

		int[] seed = new int[4];
		channel.writeInbound(new LoginRequest(new PlayerCredentials(name, password, 0, 0),
				new IsaacRandomPair(new IsaacRandom(seed), new IsaacRandom(seed)), false, reconnecting, 317, new int[9]));
	}

	/**
	 * Notes what the server sends.
	 * @param message What it sent.
	 */
	private void receive(Object message) {
		if (message instanceof LoginResponse response) {
			answers.add(response.getStatus());
		} else if (message instanceof GamePacket packet && packet.getOpcode() == SERVER_MESSAGE) {
			ByteBuf payload = packet.getPayload();
			messages.add(payload.toString(payload.readerIndex(), payload.readableBytes() - 1, StandardCharsets.ISO_8859_1));
		}
	}

	/**
	 * Gets the player in the world with this client's name.
	 * @return The player, or {@code null}.
	 */
	Player player() {
		synchronized (context.getService(GameService.class)) {
			return World.getWorld().getPlayer(name);
		}
	}

	/**
	 * Waits for the player to be in the world.
	 * @return The player.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	Player enter() throws InterruptedException {
		Player player;
		while ((player = player()) == null) {
			if (!answers.isEmpty()) {
				throw new AssertionError(name + "'s login was refused: " + answers);
			}
			Thread.sleep(1);
		}
		channel.runPendingTasks(); // what the login queued for the network thread
		if (answer() != LoginConstants.STATUS_OK) {
			throw new AssertionError(name + " is in the world, but its login was refused");
		}
		return player;
	}

	/**
	 * Waits for the login to be answered.
	 * @return The status.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	int answer() throws InterruptedException {
		return answers.take();
	}

	/**
	 * Gets whether the login has been answered, and {@link #answer} has not
	 * returned it yet.
	 * @return {@code true} if so.
	 */
	boolean isAnswered() {
		return !answers.isEmpty();
	}

	/**
	 * Sends an event. The next pulse handles it.
	 * @param event The event.
	 */
	void send(Event event) {
		channel.pipeline().fireChannelRead(event);
	}

	/**
	 * Gets the chat box messages it has been sent.
	 * @return The messages, oldest first.
	 */
	List<String> messages() {
		return messages;
	}

	/**
	 * Closes the connection.
	 */
	void disconnect() {
		channel.close();
		channel.runPendingTasks();
	}

	/**
	 * Gets whether the connection is open.
	 * @return {@code true} if it is.
	 */
	boolean isConnected() {
		return channel.isOpen();
	}

}
