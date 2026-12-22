package org.apollo.util.plugin;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import org.apollo.io.PluginMetaDataParser;
import org.junit.jupiter.api.Test;

/**
 * Tests the order plugins load in. Apollo once recursed on the plugin itself
 * rather than its dependencies, so dependencies were never loaded first: a
 * plugin worked only if it touched its dependencies once the game ran.
 */
public class TestPluginManager {

	/**
	 * Makes a plugin's meta data.
	 * @param id The id.
	 * @param dependencies The ids it depends on.
	 * @return The meta data.
	 */
	private static PluginMetaData plugin(String id, String... dependencies) {
		return new PluginMetaData(id, id, "", new String[0], new String[0], dependencies, 1);
	}

	/**
	 * Gets the ids of plugins in load order.
	 * @param plugins The plugins.
	 * @return The ids.
	 * @throws DependencyException if they cannot be ordered.
	 */
	private static List<String> order(PluginMetaData... plugins) throws DependencyException {
		return PluginManager.loadOrder(List.of(plugins)).stream().map(PluginMetaData::getId).toList();
	}

	/**
	 * Tests that dependencies load first, and that the order is otherwise by
	 * id, whatever order the plugins are found in.
	 * @throws DependencyException if they cannot be ordered.
	 */
	@Test
	public void testDependenciesFirst() throws DependencyException {
		assertEquals(List.of("prayer", "magic", "combat", "logout"),
				order(plugin("combat", "prayer", "magic"), plugin("logout"), plugin("magic", "prayer"), plugin("prayer")));
		assertEquals(List.of("a", "b", "c"), order(plugin("c"), plugin("b"), plugin("a")));
	}

	/**
	 * Tests that a missing dependency and a cycle are errors.
	 */
	@Test
	public void testErrors() {
		assertThrows(DependencyException.class, () -> order(plugin("combat", "nothing")));
		assertThrows(DependencyException.class, () -> order(plugin("a", "b"), plugin("b", "c"), plugin("c", "a")));
	}

	/**
	 * Tests the game's own plugins: every dependency loads before the plugin
	 * that needs it.
	 * @throws Exception if a plugin.xml cannot be read.
	 */
	@Test
	public void testGamePlugins() throws Exception {
		List<PluginMetaData> plugins = new ArrayList<>();
		for (File dir : new File("data/plugins").listFiles(File::isDirectory)) {
			File xml = new File(dir, "plugin.xml");
			if (xml.exists()) {
				try (InputStream is = new FileInputStream(xml)) {
					plugins.add(new PluginMetaDataParser(is).parse());
				}
			}
		}
		List<String> order = PluginManager.loadOrder(plugins).stream().map(PluginMetaData::getId).toList();
		assertEquals(plugins.size(), order.size());
		assertTrue(order.indexOf("prayer") < order.indexOf("magic"));
		assertTrue(order.indexOf("magic") < order.indexOf("combat"));
	}

}
