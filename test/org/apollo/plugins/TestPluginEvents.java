package org.apollo.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Checks that no plugin handles the numbered item or object option events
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

}
