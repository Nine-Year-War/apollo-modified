package org.apollo;

import java.io.FileInputStream;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.util.xml.XmlNode;
import org.apollo.util.xml.XmlParser;

/**
 * A class which manages {@link Service}s.
 * @author Graham
 */
public final class ServiceManager {

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(ServiceManager.class.getName());

	/**
	 * The service map, in the order the services are listed in.
	 */
	private final Map<Class<? extends Service>, Service> services = new LinkedHashMap<Class<? extends Service>, Service>();

	/**
	 * Creates and initializes the {@link ServiceManager}.
	 * @throws Exception if an error occurs.
	 */
	public ServiceManager() throws Exception {
		init();
	}

	/**
	 * Creates a {@link ServiceManager} with the given services, rather than
	 * those {@code data/services.xml} lists.
	 * @param services The services, in order.
	 */
	public ServiceManager(Service... services) {
		for (Service service : services) {
			this.services.put(service.getClass(), service);
		}
	}

	/**
	 * Initializes this service manager.
	 * @throws Exception if an error occurs.
	 */
	@SuppressWarnings("unchecked")
	private void init() throws Exception {
		logger.info("Registering services...");

		XmlParser parser = new XmlParser();
		XmlNode rootNode;

		try (InputStream is = new FileInputStream("data/services.xml")) {
			rootNode = parser.parse(is);
		}

		if (!rootNode.getName().equals("services")) {
			throw new Exception("unexpected name of root node");
		}

		for (XmlNode childNode : rootNode) {
			if (!childNode.getName().equals("service")) {
				throw new Exception("unexpected name of child node");
			}

			if (!childNode.hasValue()) {
				throw new Exception("child node must have a value!");
			}

			Class<? extends Service> clazz = (Class<? extends Service>) Class.forName(childNode.getValue());
			register((Class<Service>) clazz, clazz.getDeclaredConstructor().newInstance());
		}
	}

	/**
	 * Registers a service.
	 * @param <S> The type of service.
	 * @param clazz The service's class.
	 * @param service The service.
	 */
	private <S extends Service> void register(Class<S> clazz, S service) {
		logger.fine("Registering service: " + clazz + "...");
		services.put(clazz, service);
	}

	/**
	 * Gets a service.
	 * @param <S> The type of service.
	 * @param clazz The service class.
	 * @return The service.
	 */
	@SuppressWarnings("unchecked")
	public <S extends Service> S getService(Class<S> clazz) {
		return (S) services.get(clazz);
	}

	/**
	 * Starts all the services.
	 */
	public void startAll() {
		logger.info("Starting services...");
		for (Service service : services.values()) {
			logger.fine("Starting service: " + service.getClass().getName() + "...");
			service.start();
		}
	}

	/**
	 * Stops all the services, in the order they are listed in: the game before
	 * the login service, which writes the players the game saves as it stops.
	 */
	public void stopAll() {
		logger.info("Stopping services...");
		for (Service service : services.values()) {
			try {
				service.stop();
			} catch (RuntimeException e) {
				logger.log(Level.SEVERE, "Error whilst stopping " + service.getClass().getName() + ".", e);
			}
		}
	}

	/**
	 * Sets the context of all services.
	 * @param ctx The server context.
	 */
	public void setContext(ServerContext ctx) {
		for (Service s : services.values()) {
			s.setContext(ctx);
		}
	}

}
