package org.apollo.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.fs.parser.StaticObjectDefinitionParser;
import org.apollo.game.model.def.StaticObjectDefinition;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Checks what the plugins ask to hear of. No plugin may handle the numbered item or object option events
 * (FirstItemActionEvent and so on). An event goes to the chain of its most
 * specific class that has one, so a chain for FirstItemActionEvent hides the
 * ItemActionEvent chain the bank uses: Withdraw-1 and Deposit-1 stop working.
 * Plugins handle {@code :item_action} or {@code :object_action} and check the
 * option instead.
 */
public class TestPluginEvents {

	/**
	 * An {@code on :event} for a numbered option event.
	 */
	private static final Pattern NUMBERED = Pattern
			.compile("on\\s+:event,\\s*:(first|second|third|fourth|fifth)_(item|object)_action");

	/**
	 * Tests every plugin script.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testNoNumberedOptionChains() throws IOException {
		List<Path> scripts;
		try (Stream<Path> files = Files.walk(Path.of("data", "plugins"))) {
			scripts = files.filter(path -> path.toString().endsWith(".rb")).toList();
		}
		assertFalse(scripts.isEmpty());
		for (Path script : scripts) {
			assertFalse(NUMBERED.matcher(Files.readString(script)).find(),
					script + " handles a numbered option event, hiding the bank's chain");
		}
	}

	/**
	 * A rock in the mining plugin, and what it turns into when it is empty.
	 */
	private static final Pattern ROCK = Pattern.compile("(\\d+)\\s*=>\\s*(\\d+)");

	/**
	 * Tests that every object the mining plugin takes for a rock is one in
	 * the cache.
	 * @throws Exception if the script or the cache cannot be read.
	 */
	@Test
	public void testRocks() throws Exception {
		File cache = new File("data/fs/377");
		Assumptions.assumeTrue(cache.isDirectory(), "the 377 cache is not in data/fs/377");
		StaticObjectDefinition[] objects;
		try (IndexedFileSystem fs = new IndexedFileSystem(cache, true)) {
			objects = new StaticObjectDefinitionParser(fs).parse();
		}

		int rocks = 0;
		Matcher matcher = ROCK.matcher(Files.readString(Path.of("data", "plugins", "mining", "ore.rb")));
		while (matcher.find()) {
			for (int group = 1; group <= 2; group++) {
				StaticObjectDefinition object = objects[Integer.parseInt(matcher.group(group))];
				assertEquals("Rocks", object.getName(), matcher.group());
				assertEquals("Mine", object.getOption(0), matcher.group());
				assertEquals("Prospect", object.getOption(1), matcher.group());
			}
			rocks++;
		}
		assertTrue(rocks > 0);
	}

}
