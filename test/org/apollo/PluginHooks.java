package org.apollo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.jruby.embed.ScriptingContainer;

/**
 * Knows which lines of the plugins' hooks (their {@code on} blocks) have run,
 * by JRuby's own count of every line. A hook is where a plugin meets the
 * server. If nothing uses one as it is installed, the tests of what is behind
 * it say nothing about whether a player can ever get there.
 */
final class PluginHooks {

	/**
	 * The plugins.
	 */
	private static final Path PLUGINS = Path.of("data", "plugins");

	/**
	 * The start of a hook, and how far in it is.
	 */
	private static final Pattern HOOK = Pattern.compile("(\\s*)on[ (]\\s*:\\w+.*");

	/**
	 * JRuby, the one the plugins run in: there is one in a JVM.
	 */
	private final ScriptingContainer ruby = new ScriptingContainer();

	/**
	 * How often each line had run once the plugins were loaded, by script.
	 */
	private Map<Path, List<Long>> loaded;

	/**
	 * Starts counting. The plugins must not have been loaded yet.
	 */
	PluginHooks() {
		ruby.runScriptlet("require 'coverage'; Coverage.start(eval: true, lines: true)");
	}

	/**
	 * Notes that the plugins have been loaded: what runs from now on is a
	 * player's doing, or a tick's.
	 */
	void loaded() {
		loaded = counts();
	}

	/**
	 * Finds what has not run of the hooks since the plugins were loaded.
	 * @return The lines, each with where it is.
	 * @throws IOException if a script cannot be read.
	 */
	List<String> unused() throws IOException {
		Map<Path, List<Long>> now = counts();
		List<Path> scripts;
		try (Stream<Path> files = Files.walk(PLUGINS)) {
			scripts = files.filter(path -> path.toString().endsWith(".rb") && !path.endsWith("bootstrap.rb")).sorted().toList();
		}
		List<String> unused = new ArrayList<>();
		for (Path script : scripts) {
			Path key = script.toAbsolutePath().normalize();
			if (!now.containsKey(key)) {
				unused.add(script + " is not loaded: is it in its plugin.xml?");
				continue;
			}
			List<String> lines = Files.readAllLines(script);
			for (int line = 0; line < lines.size(); line++) {
				Matcher hook = HOOK.matcher(lines.get(line));
				if (!hook.matches()) {
					continue;
				}
				int last = line;
				if (lines.get(line).matches(".*\\bdo(\\s*\\|[^|]*\\|)?\\s*")) {
					last += lines.subList(line, lines.size()).indexOf(hook.group(1) + "end");
					line++; // it runs as the plugin loads
				}
				for (; line <= last; line++) {
					Long before = loaded.get(key).get(line), after = now.get(key).get(line);
					if (after != null && after.equals(before)) {
						unused.add(script + ":" + (line + 1) + ": " + lines.get(line).strip());
					}
				}
				line = last;
			}
		}
		return unused;
	}

	/**
	 * Gets how often every line has run.
	 * @return The counts, by script: {@code null} for a line there is nothing
	 * to run on.
	 */
	@SuppressWarnings("unchecked")
	private Map<Path, List<Long>> counts() {
		Map<Path, List<Long>> counts = new HashMap<>();
		((Map<String, List<Long>>) ruby.runScriptlet("Coverage.peek_result.transform_values { |script| script[:lines] }"))
				.forEach((script, lines) -> counts.put(Path.of(script).normalize(), new ArrayList<>(lines)));
		return counts;
	}

}
