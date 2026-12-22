package org.apollo.util.plugin;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

import org.apollo.io.PluginMetaDataParser;
import org.xml.sax.SAXException;

/**
 * A class which manages plugins.
 * @author Graham
 */
public final class PluginManager {

	/**
	 * The plugin context.
	 */
	private final PluginContext context;

	/**
	 * A set of all author names.
	 */
	private SortedSet<String> authors = new TreeSet<String>();

	/**
	 * Creates the plugin manager.
	 * @param context The plugin context.
	 */
	public PluginManager(PluginContext context) {
		this.context = context;
		initAuthors();
	}

	/**
	 * Populates the list with the authors of the Apollo core.
	 */
	private void initAuthors() {
		// Please don't remove or add names here, unless that person worked on
		// the Apollo core! See the notice in CreditsCommandListener for more
		// information about why we think you shouldn't (tl;dr we put loads of
		// effort into it for free, keeping the credits intact is the least you
		// can do in return).
		//
		// If you want to add your own name, make a plugin and add your name
		// to the plugin.xml file.
		//
		// Thank you!
		authors.add("Graham");
		authors.add("Blake");
	}

	/**
	 * Creates an iterator for the set of authors.
	 * @return The iterator.
	 */
	public Iterator<String> createAuthorsIterator() {
		return authors.iterator();
	}

	/**
	 * Starts the plugin system by finding and loading all the plugins.
	 * @throws SAXException if a SAX error occurs.
	 * @throws IOException if an I/O error occurs.
	 * @throws DependencyException if a dependency could not be resolved.
	 */
	public void start() throws IOException, SAXException, DependencyException {
		PluginEnvironment env = new RubyPluginEnvironment(); // TODO isolate plugins if possible in the future!
		env.setContext(context);

		for (PluginMetaData plugin : loadOrder(findPlugins())) {
			for (String script : plugin.getScripts()) {
				File f = new File("./data/plugins/" + plugin.getId() + "/" + script); // TODO get from metadata obj?
				try (InputStream is = new FileInputStream(f)) {
					env.parse(is, f.getAbsolutePath());
				}
			}
		}
	}

	/**
	 * Puts plugins in the order they load in: every plugin after the plugins
	 * it depends on, and otherwise by id, so the order is the same on every
	 * machine. A plugin's scripts may then use its dependencies' as they
	 * load, not only once the game runs.
	 * @param plugins The plugins.
	 * @return The plugins, in load order.
	 * @throws DependencyException if a dependency is missing or plugins
	 *     depend on each other in a cycle.
	 */
	static List<PluginMetaData> loadOrder(Collection<PluginMetaData> plugins) throws DependencyException {
		Map<String, PluginMetaData> byId = new TreeMap<>(createMap(plugins));
		List<PluginMetaData> order = new ArrayList<>();
		Set<PluginMetaData> loading = new HashSet<>();
		for (PluginMetaData plugin : byId.values()) {
			visit(plugin, byId, loading, order);
		}
		return order;
	}

	/**
	 * Adds a plugin to the load order after its dependencies.
	 * @param plugin The plugin.
	 * @param plugins The plugins, by id.
	 * @param loading The plugins whose dependencies are being added.
	 * @param order The load order so far.
	 * @throws DependencyException if a dependency is missing or plugins
	 *     depend on each other in a cycle.
	 */
	private static void visit(PluginMetaData plugin, Map<String, PluginMetaData> plugins, Set<PluginMetaData> loading,
			List<PluginMetaData> order) throws DependencyException {
		if (order.contains(plugin)) {
			return;
		}
		if (!loading.add(plugin)) {
			throw new DependencyException("Cyclic dependency involving " + plugin.getId() + ".");
		}
		for (String dependencyId : plugin.getDependencies()) {
			PluginMetaData dependency = plugins.get(dependencyId);
			if (dependency == null) {
				throw new DependencyException("Unresolved dependency: " + dependencyId + ".");
			}
			visit(dependency, plugins, loading, order);
		}
		loading.remove(plugin);
		order.add(plugin);
	}

	/**
	 * Finds plugins and loads their meta data.
	 * @return A collection of plugin meta data objects.
	 * @throws IOException if an I/O error occurs.
	 * @throws SAXException if a SAX error occurs.
	 */
	private Collection<PluginMetaData> findPlugins() throws IOException, SAXException {
		Collection<PluginMetaData> plugins = new ArrayList<PluginMetaData>();
		File dir = new File("./data/plugins");
		for (File plugin : dir.listFiles()) {
			if (plugin.isDirectory() && !plugin.getName().startsWith(".")) {
				File xml = new File(plugin, "plugin.xml");
				if (xml.exists()) {
					try (InputStream is = new FileInputStream(xml)) {
						PluginMetaDataParser parser = new PluginMetaDataParser(is);
						PluginMetaData meta = parser.parse();
						for (String author : meta.getAuthors()) {
							authors.add(author);
						}
						plugins.add(meta);
					}
				}
			}
		}
		return Collections.unmodifiableCollection(plugins);
	}

	/**
	 * Creates a plugin map from a collection.
	 * @param plugins The plugin collection.
	 * @return The plugin map.
	 */
	private static Map<String, PluginMetaData> createMap(Collection<PluginMetaData> plugins) {
		Map<String, PluginMetaData> map = new HashMap<String, PluginMetaData>();
		for (PluginMetaData plugin : plugins) {
			map.put(plugin.getId(), plugin);
		}
		return Collections.unmodifiableMap(map);
	}

}
