package org.apollo.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.fs.parser.StaticObjectDefinitionParser;
import org.apollo.game.command.Command;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.game.model.area.Area;
import org.apollo.game.model.area.AreaMap;
import org.apollo.game.model.def.StaticObjectDefinition;
import org.apollo.security.PlayerCredentials;
import org.apollo.util.plugin.PluginContext;
import org.jruby.embed.EvalFailedException;
import org.jruby.embed.LocalContextScope;
import org.jruby.embed.LocalVariableBehavior;
import org.jruby.embed.ScriptingContainer;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
	 * Tests {@code on :enter_area} and {@code on :leave_area}: called with the
	 * player and the area they name, for no other area, and once each time.
	 * @throws IOException if the script cannot be read.
	 */
	@Test
	public void testAreaEvents() throws IOException {
		ScriptingContainer ruby = new ScriptingContainer(LocalContextScope.SINGLETHREAD, LocalVariableBehavior.PERSISTENT);
		ruby.runScriptlet(Files.readString(Path.of("data", "plugins", "bootstrap.rb")));
		AreaMap areas = World.getWorld().getAreaMap();
		Area pit = new Area("pit", List.of(new Area.Bounds(3200, 3200, 3207, 3207, 0, 3)), Map.of());
		Area lobby = new Area("lobby", List.of(new Area.Bounds(3208, 3200, 3215, 3207, 0, 3)), Map.of());
		areas.add(pit);
		areas.add(lobby);
		try {
			ruby.runScriptlet("$seen = []; "
					+ "on(:enter_area, :pit) { |player, area| $seen << \"#{player.name} in #{area.name}\" }; "
					+ "on(:leave_area, :pit) { |player, area| $seen << \"#{player.name} out of #{area.name}\" }");
			Player player = new Player(new PlayerCredentials("walker", "pw", 0, 0), new Position(3210, 3203));
			for (int x : new int[] { 3210, 3207, 3206, 3208, 3220, 3200 }) {
				player.setPosition(new Position(x, 3203));
				areas.update(List.of(player));
			}
			areas.leave(player); // logging out
			assertEquals(List.of("walker in pit", "walker out of pit", "walker in pit", "walker out of pit"),
					ruby.runScriptlet("$seen"));
		} finally {
			areas.remove(pit);
			areas.remove(lobby);
			ruby.runScriptlet("$seen = nil");
			ruby.terminate();
		}
	}

	/**
	 * Tests {@code safely}: whatever goes wrong inside is logged and goes no
	 * further, a script's own mistakes and a Java {@link Error} alike, and
	 * what goes right is returned.
	 * @throws IOException if the script cannot be read.
	 */
	@Test
	public void testSafely() throws IOException {
		ScriptingContainer ruby = new ScriptingContainer(LocalContextScope.SINGLETHREAD, LocalVariableBehavior.PERSISTENT);
		try {
			ruby.runScriptlet(Files.readString(Path.of("data", "plugins", "bootstrap.rb")));
			ruby.runScriptlet("def deeper(n) = deeper(n + 1) + 1");
			for (String failure : new String[] { "raise 'x'", "raise NotImplementedError", "nobody_home", "deeper(0)", "require 'nowhere'",
					"exit", "raise java.lang.IllegalStateException.new('x')", "raise java.lang.NoSuchMethodError.new('x')" }) {
				assertEquals("nil after", ruby.runScriptlet("\"#{safely('a test', 'nobody') { " + failure + " }.inspect} after\""), failure);
			}
			ruby.runScriptlet("class Unspeakable < StandardError; def to_s = raise('to_s'); def message = raise('message'); end");
			assertEquals("nil after", ruby.runScriptlet("\"#{safely('a test', Unspeakable.new) { raise Unspeakable }.inspect} after\""),
					"what cannot be described");
			assertEquals(5L, ruby.runScriptlet("safely('a test') { 5 }"));
			assertEquals(List.of(1L, 3L), ruby.runScriptlet("[1, 2, 3, 4].each_with_object([]) { |n, seen| "
					+ "break seen if n == 4; safely('a test') { next if n == 2; seen << n } }"));
			assertEquals("out", ruby.runScriptlet("catch(:done) { safely('a test') { throw :done, 'out' } }"));
		} finally {
			ruby.terminate();
		}
	}

	/**
	 * Tests two plugins with a command of the same name: the second does not
	 * load, and says which script has it, and where. The first keeps it.
	 * @throws IOException if the script cannot be read.
	 */
	@Test
	public void testTakenCommand() throws IOException {
		ScriptingContainer ruby = new ScriptingContainer(LocalContextScope.SINGLETHREAD, LocalVariableBehavior.PERSISTENT);
		try {
			ruby.runScriptlet(Files.readString(Path.of("data", "plugins", "bootstrap.rb")));
			ruby.put("$ctx", new PluginContext(null));
			String script = "$ran = []\n\non(:command, :%s) { |player, command| $ran << '%s' }";
			ruby.runScriptlet(new StringReader(script.formatted("takencommand", "first")), "/plugins/one/first.rb");
			Exception refusal = assertThrows(EvalFailedException.class,
					() -> ruby.runScriptlet(new StringReader(script.formatted("TakenCommand", "second")), "/plugins/two/second.rb"));
			assertTrue(refusal.getMessage().contains("::takencommand"), refusal.getMessage());
			assertTrue(refusal.getMessage().contains("/plugins/one/first.rb:3"), refusal.getMessage());
			assertTrue(refusal.getMessage().contains("/plugins/two/second.rb:3"), refusal.getMessage());

			Player player = new Player(new PlayerCredentials("typist", "pw", 0, 0), new Position(3210, 3203));
			World.getWorld().getCommandDispatcher().dispatch(player, new Command("takencommand", new String[0]));
			assertEquals(List.of("first"), ruby.runScriptlet("$ran"));
		} finally {
			ruby.terminate();
		}
	}

	/**
	 * Tests that what handles an event says which script it is in and where,
	 * for the log, also when it was defined by one of the shorter ways.
	 * @throws IOException if the script cannot be read.
	 */
	@Test
	public void testWhereHandlersAre() throws IOException {
		ScriptingContainer ruby = new ScriptingContainer(LocalContextScope.SINGLETHREAD, LocalVariableBehavior.PERSISTENT);
		try {
			ruby.runScriptlet(Files.readString(Path.of("data", "plugins", "bootstrap.rb")));
			ruby.runScriptlet("$handlers = []; $ctx = Object.new; def $ctx.add_last_event_handler(_event, handler) = $handlers << handler");
			ruby.runScriptlet(new StringReader("on(:event, :walk) { |ctx, player, event| }\non(:button, 5) { |player| }\n\n"
					+ "on(:player_option, 1) { |player, target| }\n"), "/plugins/one/first.rb");
			assertEquals(List.of("/plugins/one/first.rb:1", "/plugins/one/first.rb:2", "/plugins/one/first.rb:4"),
					ruby.runScriptlet("$handlers.map { |handler| java.lang.String.value_of(handler) }"));
		} finally {
			ruby.terminate();
		}
	}

	/**
	 * Tests the list of {@code ::maxbank}: comments and empty lines are
	 * skipped, and a line that is not an item stops the plugin from loading,
	 * and says which line it is.
	 * @param folder A folder for the lists.
	 * @throws IOException if a file cannot be read or written.
	 */
	@Test
	public void testMaxBankList(@TempDir Path folder) throws IOException {
		ScriptingContainer ruby = new ScriptingContainer(LocalContextScope.SINGLETHREAD, LocalVariableBehavior.PERSISTENT);
		try {
			ruby.runScriptlet(Files.readString(Path.of("data", "plugins", "bootstrap.rb")));
			ruby.put("$ctx", new PluginContext(null));
			ruby.runScriptlet(Files.readString(Path.of("data", "plugins", "cmd-bank", "maxbank.rb")));
			Path list = folder.resolve("list.txt");
			ruby.put("$list", list.toString());

			Files.writeString(list, "# id\tname\r\n995\tCoins\r\n\r\n1050\tSanta hat\r\n995\tCoins\r\n");
			assertEquals(List.of(995L, 1050L), ruby.runScriptlet("MaxBank.load($list)"));

			for (String line : new String[] { "Coins\t995", "995 Coins", "995", "-1\tNothing" }) {
				Files.writeString(list, "1050\tSanta hat\n" + line + "\n");
				Exception refusal = assertThrows(EvalFailedException.class, () -> ruby.runScriptlet("MaxBank.load($list)"), line);
				assertTrue(refusal.getMessage().contains("list.txt:2: "), refusal.getMessage());
			}
		} finally {
			ruby.terminate();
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
