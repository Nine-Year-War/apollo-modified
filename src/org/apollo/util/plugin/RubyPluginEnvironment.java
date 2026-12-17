package org.apollo.util.plugin;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.jruby.embed.LocalContextScope;
import org.jruby.embed.LocalVariableBehavior;
import org.jruby.embed.ScriptingContainer;

/**
 * A {@link PluginEnvironment} which uses Ruby.
 * @author Graham
 */
public final class RubyPluginEnvironment implements PluginEnvironment {

	/**
	 * The path of the bootstrap script, which must be evaluated before any
	 * plugin scripts.
	 */
	private static final Path BOOTSTRAPPER = Path.of("data", "plugins", "bootstrap.rb");

	/**
	 * The scripting container. A dedicated (non-singleton) runtime is used so
	 * the server never shares global Ruby state with other JRuby users in the
	 * same JVM.
	 */
	private final ScriptingContainer container = new ScriptingContainer(LocalContextScope.SINGLETHREAD, LocalVariableBehavior.TRANSIENT);

	/**
	 * Creates and bootstraps the Ruby plugin environment.
	 * @throws IOException if an I/O error occurs during bootstrapping.
	 */
	public RubyPluginEnvironment() throws IOException {
		parseBootstrapper();
	}

	/**
	 * Parses the bootstrapper.
	 * @throws IOException if an I/O error occurs.
	 */
	private void parseBootstrapper() throws IOException {
		try (InputStream is = Files.newInputStream(BOOTSTRAPPER)) {
			parse(is, BOOTSTRAPPER.toAbsolutePath().toString());
		}
	}

	@Override
	public void parse(InputStream is, String name) {
		container.runScriptlet(is, name);
	}

	@Override
	public void setContext(PluginContext context) {
		container.put("$ctx", context);
	}

}
