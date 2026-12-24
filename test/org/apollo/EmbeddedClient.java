package org.apollo;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.stream.Collectors;

import org.apollo.game.GameConstants;
import org.apollo.game.GameService;
import org.apollo.game.event.Event;
import org.apollo.game.event.impl.ButtonEvent;
import org.apollo.game.event.impl.KeepAliveEvent;
import org.apollo.game.event.impl.SwitchItemEvent;
import org.apollo.game.model.Inventory;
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
import org.apollo.tools.InterfaceDumper;
import org.apollo.tools.InterfaceDumper.Component;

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
	 * The opcode of a right-click option on other players.
	 */
	private static final int PLAYER_OPTION = 104;

	/**
	 * The opcodes of every item, and of some items, of an inventory.
	 */
	private static final int ITEMS = 53, SLOTTED_ITEMS = 34;

	/**
	 * The opcodes of a config, a text on an interface, a tab's interface and
	 * the crossed swords.
	 */
	private static final int CONFIG = 36, INTERFACE_TEXT = 126, TAB_INTERFACE = 71, MULTI_COMBAT = 61;

	/**
	 * The option types of buttons that switch a config when clicked: from 0 to
	 * 1 and back, or to the button's own value.
	 */
	private static final int TOGGLE = 4, SELECT = 5;

	/**
	 * The script instruction that reads a config.
	 */
	private static final int READ_CONFIG = 5;

	/**
	 * The buttons in the client's cache that switch a config, by their ids.
	 */
	private static Map<Integer, Component> switches;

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
	 * The right-click options it shows on other players, by their slots.
	 */
	private final Map<Integer, String> options = new ConcurrentHashMap<>();

	/**
	 * The ids of the items it shows, by the interface of their inventory: -1
	 * where a slot is empty.
	 */
	private final Map<Integer, int[]> items = new ConcurrentHashMap<>();

	/**
	 * The configs it shows things by, by their ids.
	 */
	private final Map<Integer, Integer> configs = new ConcurrentHashMap<>();

	/**
	 * The texts it shows, by their interfaces.
	 */
	private final Map<Integer, String> texts = new ConcurrentHashMap<>();

	/**
	 * The interfaces on its tabs, by the tabs' ids.
	 */
	private final Map<Integer, Integer> tabs = new ConcurrentHashMap<>();

	/**
	 * Whether it shows the crossed swords.
	 */
	private boolean multiCombat;

	/**
	 * How many configs it has been sent.
	 */
	private int configsSent;

	/**
	 * How many times what was written has been sent on its way.
	 */
	private int flushes;

	/**
	 * The channel.
	 */
	private final EmbeddedChannel channel;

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
	 * Connects from this computer and asks to log in.
	 * @param context The server's context.
	 * @param name The player's name.
	 * @param password The password.
	 * @param reconnecting Whether the client says it lost its connection.
	 */
	EmbeddedClient(ServerContext context, String name, String password, boolean reconnecting) {
		this(context, name, password, reconnecting, InetAddress.getLoopbackAddress());
	}

	/**
	 * Connects from an address and asks to log in.
	 * @param context The server's context.
	 * @param name The player's name.
	 * @param password The password.
	 * @param reconnecting Whether the client says it lost its connection.
	 * @param address The address.
	 */
	EmbeddedClient(ServerContext context, String name, String password, boolean reconnecting, InetAddress address) {
		channel = new EmbeddedChannel() {

			@Override
			protected SocketAddress remoteAddress0() {
				return new InetSocketAddress(address, 50000);
			}

		};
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

			@Override
			public void flush(ChannelHandlerContext ctx) {
				flushes++;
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
		} else if (message instanceof GamePacket packet && packet.getOpcode() == PLAYER_OPTION) {
			ByteBuf payload = packet.getPayload();
			String text = payload.toString(payload.readerIndex() + 2, payload.readableBytes() - 3, StandardCharsets.ISO_8859_1);
			if (text.equalsIgnoreCase("null")) {
				options.remove(-payload.getByte(payload.readerIndex()));
			} else {
				options.put(-payload.getByte(payload.readerIndex()), text);
			}
		} else if (message instanceof GamePacket packet && packet.getOpcode() == ITEMS) {
			receiveItems(packet.getPayload().duplicate());
		} else if (message instanceof GamePacket packet && packet.getOpcode() == SLOTTED_ITEMS) {
			receiveSlottedItems(packet.getPayload().duplicate());
		} else if (message instanceof GamePacket packet && packet.getOpcode() == CONFIG) {
			ByteBuf payload = packet.getPayload().duplicate();
			configs.put(payload.readUnsignedShortLE(), (int) payload.readByte());
			configsSent++;
		} else if (message instanceof GamePacket packet && packet.getOpcode() == INTERFACE_TEXT) {
			ByteBuf payload = packet.getPayload().duplicate();
			String text = payload.readCharSequence(payload.readableBytes() - 3, StandardCharsets.ISO_8859_1).toString();
			payload.skipBytes(1); // the end of the text
			texts.put(payload.readUnsignedByte() << 8 | payload.readByte() - 128 & 0xFF, text);
		} else if (message instanceof GamePacket packet && packet.getOpcode() == TAB_INTERFACE) {
			ByteBuf payload = packet.getPayload().duplicate();
			int interfaceId = payload.readUnsignedShort();
			tabs.put(payload.readByte() - 128 & 0xFF, interfaceId);
		} else if (message instanceof GamePacket packet && packet.getOpcode() == MULTI_COMBAT) {
			multiCombat = packet.getPayload().getByte(packet.getPayload().readerIndex()) == 1;
		}
	}

	/**
	 * Shows every item of an inventory.
	 * @param payload The packet's payload.
	 */
	private void receiveItems(ByteBuf payload) {
		int interfaceId = payload.readUnsignedShort();
		int[] ids = new int[payload.readUnsignedShort()];
		for (int slot = 0; slot < ids.length; slot++) {
			if (payload.readUnsignedByte() == 255) {
				payload.skipBytes(Integer.BYTES); // the amount
			}
			int low = payload.readByte() - 128 & 0xFF;
			ids[slot] = (payload.readUnsignedByte() << 8 | low) - 1;
		}
		items.put(interfaceId, ids);
	}

	/**
	 * Shows some items of an inventory.
	 * @param payload The packet's payload.
	 */
	private void receiveSlottedItems(ByteBuf payload) {
		int[] ids = items.get(payload.readUnsignedShort());
		while (payload.isReadable()) {
			int slot = payload.getByte(payload.readerIndex()) >= 0 ? payload.readUnsignedByte() : payload.readUnsignedShort() - 32768;
			int id = payload.readUnsignedShort() - 1;
			if (payload.readUnsignedByte() == 255) {
				payload.skipBytes(Integer.BYTES); // the amount
			}
			if (ids != null) {
				ids[slot] = id;
			}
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
	 * Drags an item onto another slot, as the real client does: it swaps the
	 * two on its own screen first, and then tells the server.
	 * @param interfaceId The inventory's interface.
	 * @param from The slot the item is in.
	 * @param to The slot it is dropped on.
	 */
	void drag(int interfaceId, int from, int to) {
		int[] ids = items.get(interfaceId);
		int dragged = ids[from];
		ids[from] = ids[to];
		ids[to] = dragged;
		send(new SwitchItemEvent(interfaceId, false, from, to));
	}

	/**
	 * Gets the buttons that switch a config on the client's own screen before
	 * it tells the server.
	 * @return The buttons, by their ids.
	 */
	static synchronized Map<Integer, Component> switches() {
		if (switches == null) {
			try {
				switches = InterfaceDumper.load(EmbeddedServer.CACHE).stream()
						.filter(component -> component != null && (component.optionType() == TOGGLE || component.optionType() == SELECT)
								&& component.scripts().length > 0 && component.scripts()[0][0] == READ_CONFIG)
						.collect(Collectors.toMap(Component::id, component -> component, (a, b) -> a, TreeMap::new));
			} catch (Exception e) {
				throw new AssertionError("the interfaces cannot be read", e);
			}
		}
		return switches;
	}

	/**
	 * Gets the config a button switches.
	 * @param button The button, one of {@link #switches}.
	 * @return The config's id.
	 */
	static int configOf(int button) {
		return switches().get(button).scripts()[0][1];
	}

	/**
	 * Clicks a button, as the real client does: if it switches a config, the
	 * client does so first, and then tells the server.
	 * @param button The button.
	 */
	void press(int button) {
		Component component = switches().get(button);
		if (component != null) {
			int config = configOf(button);
			configs.put(config, component.optionType() == TOGGLE ? 1 - configs.getOrDefault(config, 0) : component.comparators()[0][1]);
		}
		send(new ButtonEvent(button));
	}

	/**
	 * Sends as many events as the server handles in a pulse, so that whatever
	 * is sent after them before the next is lost.
	 */
	void flood() {
		for (int i = 0; i < GameConstants.EVENTS_PER_PULSE; i++) {
			send(new KeepAliveEvent());
		}
	}

	/**
	 * Gets whether this client shows the items the server has.
	 * @param interfaceId The inventory's interface.
	 * @param inventory The server's inventory.
	 * @return {@code true} if every slot is the same.
	 */
	boolean shows(int interfaceId, Inventory inventory) {
		int[] ids = Arrays.stream(inventory.getItems()).mapToInt(item -> item == null ? -1 : item.getId()).toArray();
		return Arrays.equals(ids, items.get(interfaceId));
	}

	/**
	 * Gets the chat box messages it has been sent.
	 * @return The messages, oldest first.
	 */
	List<String> messages() {
		return messages;
	}

	/**
	 * Gets how many times what was written has been sent on its way, which the
	 * game does once a tick.
	 * @return The number.
	 */
	int flushes() {
		return flushes;
	}

	/**
	 * Gets the right-click options it shows on other players.
	 * @return The options, by their slots.
	 */
	Map<Integer, String> options() {
		return options;
	}

	/**
	 * Gets the configs it shows things by, as it was sent them or as its
	 * buttons have switched them, unless their values take more than a byte.
	 * @return The configs, by their ids.
	 */
	Map<Integer, Integer> configs() {
		return configs;
	}

	/**
	 * Gets how many configs it has been sent, unless their values take more
	 * than a byte.
	 * @return The number.
	 */
	int configsSent() {
		return configsSent;
	}

	/**
	 * Gets the texts it shows on interfaces.
	 * @return The texts, by their interfaces.
	 */
	Map<Integer, String> texts() {
		return texts;
	}

	/**
	 * Gets the interfaces on its tabs.
	 * @return The interfaces, by the tabs' ids.
	 */
	Map<Integer, Integer> tabs() {
		return tabs;
	}

	/**
	 * Gets whether it shows the crossed swords of multi-way combat.
	 * @return {@code true} if so.
	 */
	boolean showsMultiCombat() {
		return multiCombat;
	}

	/**
	 * Has it show what a real client may still show from before it lost its
	 * connection: "Attack", the crossed swords, a prayer, a spell and notes. It is
	 * not cleared by logging in again, so the server must say what is so.
	 */
	void showLeftovers() {
		options.put(1, "Attack");
		multiCombat = true;
		configs.put(83, 1); // Thick Skin
		configs.put(108, 3); // autocasting
		configs.put(115, 1); // withdrawing notes
		texts.put(352, "Ice Barrage");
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
