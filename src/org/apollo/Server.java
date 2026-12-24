package org.apollo;

import java.net.InetSocketAddress;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.game.model.World;
import org.apollo.net.AddressLimitHandler;
import org.apollo.net.ApolloHandler;
import org.apollo.net.HttpChannelInitializer;
import org.apollo.net.JagGrabChannelInitializer;
import org.apollo.net.NetworkConstants;
import org.apollo.net.ServiceChannelInitializer;
import org.apollo.net.release.Release;
import org.apollo.util.plugin.PluginContext;
import org.apollo.util.plugin.PluginManager;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;

/**
 * The core class of the Apollo server.
 * @author Graham
 */
public final class Server {

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(Server.class.getName());

	/**
	 * The entry point of the Apollo server application.
	 * @param args The command-line arguments passed to the application (unused:
	 * see {@code data/server.properties}).
	 */
	public static void main(String[] args) {
		try {
			ServerConfig config = ServerConfig.load(ServerConfig.DEFAULT_PATH);
			Server server = new Server(config);
			server.init();
			server.start();
			server.bind();

			Runtime.getRuntime().addShutdownHook(Thread.ofPlatform().name("apollo-shutdown").unstarted(server::shutdown));
		} catch (Throwable t) {
			logger.log(Level.SEVERE, "Error whilst starting server.", t);
			System.exit(1);
		}
	}

	/**
	 * The event loop group which accepts connections.
	 */
	private final EventLoopGroup acceptorGroup = new MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory());

	/**
	 * The event loop group which services accepted connections.
	 */
	private final EventLoopGroup ioGroup = new MultiThreadIoEventLoopGroup(NioIoHandler.newFactory());

	/**
	 * The server configuration.
	 */
	private final ServerConfig config;

	/**
	 * The service manager.
	 */
	private final ServiceManager serviceManager;

	/**
	 * The server's context.
	 */
	private ServerContext context;

	/**
	 * Creates the Apollo server.
	 * @param config The server configuration.
	 * @throws Exception if an error occurs whilst creating services.
	 */
	public Server(ServerConfig config) throws Exception {
		Package build = Server.class.getPackage();
		String version = build.getImplementationVersion();
		logger.info("Starting " + (version == null ? "Apollo" : build.getImplementationTitle() + " " + version) + "...");
		this.config = config;
		serviceManager = new ServiceManager();
	}

	/**
	 * Initialises the server.
	 * @throws ReflectiveOperationException if the release class could not be
	 * found or instantiated.
	 */
	public void init() throws ReflectiveOperationException {
		Class<? extends Release> clazz = Class.forName(config.releaseClassName()).asSubclass(Release.class);
		Release release = clazz.getDeclaredConstructor().newInstance();

		logger.info("Initialized release #" + release.getReleaseNumber() + " (game cache #" + config.cache() + ").");
		if (release.getReleaseNumber() != config.cache()) {
			logger.info("Protocol and cache revisions differ: #" + release.getReleaseNumber() + " clients will be served the #" + config.cache() + " cache.");
		}
		logger.info(config.rsaKey() == null ? "Login encryption (RSA) is disabled." : "Login encryption (RSA) is enabled: " + config.rsaKey() + ".");

		context = new ServerContext(release, config, serviceManager);
	}

	/**
	 * Binds the listeners to the configured ports.
	 */
	public void bind() {
		ApolloHandler handler = new ApolloHandler(context);

		InetSocketAddress service = new InetSocketAddress(config.servicePort());
		logger.info("Binding service listener to address: " + service + "...");
		bind(service, new ServiceChannelInitializer(handler, config.rsaKey(), NetworkConstants.LOGIN_TIME));

		InetSocketAddress http = new InetSocketAddress(config.httpPort());
		logger.info("Binding HTTP listener to address: " + http + "...");
		try {
			bind(http, new HttpChannelInitializer(handler, NetworkConstants.FILE_TIME));
		} catch (Exception e) {
			logger.log(Level.WARNING, "Binding to HTTP failed: client will use JAGGRAB as a fallback (not recommended)!", e);
		}

		InetSocketAddress jagGrab = new InetSocketAddress(config.jagGrabPort());
		logger.info("Binding JAGGRAB listener to address: " + jagGrab + "...");
		bind(jagGrab, new JagGrabChannelInitializer(handler, NetworkConstants.FILE_TIME));

		logger.info("Ready for connections.");
	}

	/**
	 * Binds a listener, blocking until it is bound.
	 * @param address The address to bind to.
	 * @param initializer The initializer of accepted channels' pipelines.
	 */
	private void bind(InetSocketAddress address, ChannelInitializer<SocketChannel> initializer) {
		ServerBootstrap bootstrap = new ServerBootstrap()
				.group(acceptorGroup, ioGroup)
				.channel(NioServerSocketChannel.class)
				.handler(new AddressLimitHandler(context.getAddressLimits()))
				.childOption(ChannelOption.TCP_NODELAY, true)
				.childHandler(initializer);

		Channel channel = bootstrap.bind(address).syncUninterruptibly().channel();
		context.getChannelGroup().add(channel);
	}

	/**
	 * Starts the server.
	 * @throws Exception if an error occurs.
	 */
	public void start() throws Exception {
		PluginManager mgr = new PluginManager(new PluginContext(context));
		mgr.start(); // TODO move this?

		serviceManager.startAll();

		// TODO move this?
		IndexedFileSystem fs = new IndexedFileSystem(config.cacheDirectory().toFile(), true);
		World.getWorld().init(config.cache(), fs, mgr);
	}

	/**
	 * Closes all listeners and connections, stops the services - which saves
	 * everyone who was playing - and releases the network threads. Invoked
	 * from a JVM shutdown hook so that the process exits cleanly when it is
	 * interrupted.
	 */
	public void shutdown() {
		logger.info("Shutting down Apollo...");
		context.getChannelGroup().close().awaitUninterruptibly();
		serviceManager.stopAll();
		acceptorGroup.shutdownGracefully().syncUninterruptibly();
		ioGroup.shutdownGracefully().syncUninterruptibly();
	}

}
