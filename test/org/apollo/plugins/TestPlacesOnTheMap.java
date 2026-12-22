package org.apollo.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.fs.parser.StaticObjectDefinitionParser;
import org.apollo.game.model.Direction;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.game.model.def.StaticObjectDefinition;
import org.apollo.game.model.region.CollisionMap;
import org.apollo.game.model.region.MapLoader;
import org.apollo.game.model.region.Region;
import org.apollo.game.model.region.RegionRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.jruby.embed.ScriptingContainer;

/**
 * Checks the places plugins name against the 377 cache's map: that teleports
 * land on open ground, and that the obelisks are there.
 */
public class TestPlacesOnTheMap {

	/**
	 * How many tiles must be in walking distance of where a teleport lands:
	 * more than any closed room or ledge has.
	 */
	private static final int OPEN_GROUND = 60;

	/**
	 * The Ruby runtime holding the plugins.
	 */
	private static ScriptingContainer ruby;

	/**
	 * Loads the plugins and the map.
	 * @throws Exception if they cannot be read.
	 */
	@BeforeAll
	public static void load() throws Exception {
		File cache = new File("data/fs/377");
		Assumptions.assumeTrue(cache.isDirectory(), "the 377 cache is not in data/fs/377");
		ruby = CombatScripts.load();
		RegionRepository regions = World.getWorld().getRegionRepository();
		try (IndexedFileSystem fs = new IndexedFileSystem(cache, true)) {
			StaticObjectDefinition.init(new StaticObjectDefinitionParser(fs).parse());
			new MapLoader(fs, regions, World.getWorld().getCollisionMap()).load();
		}
	}

	/**
	 * Clears the map.
	 */
	@AfterAll
	public static void clear() {
		World.getWorld().getRegionRepository().clear();
		StaticObjectDefinition.init(new StaticObjectDefinition[0]);
	}

	/**
	 * Tests every teleport's destination, and where it may land.
	 */
	@Test
	public void testDestinations() {
		@SuppressWarnings("unchecked")
		List<List<Object>> spells = (List<List<Object>>) ruby.runScriptlet(
				"Magic::Utility::ALL.select { |s| [:teleport, :teleother].include?(s.effect[0]) }.map { |s| [s.name, s.effect[1]] }");
		assertEquals(19, spells.size());
		List<String> closed = new ArrayList<>();
		for (List<Object> spell : spells) {
			Position destination = (Position) spell.get(1);
			int open = reachable(destination);
			if (open < OPEN_GROUND) {
				closed.add(spell.get(0) + " to " + destination + ": " + open + " tiles");
			}
		}
		assertEquals(List.of(), closed);
	}

	/**
	 * Counts the tiles that can be walked to from one, up to
	 * {@link #OPEN_GROUND}.
	 * @param from The tile.
	 * @return The number of tiles, none if it cannot be stood on.
	 */
	private static int reachable(Position from) {
		CollisionMap collision = World.getWorld().getCollisionMap();
		Set<Position> seen = new HashSet<>(Set.of(from));
		Deque<Position> queue = new ArrayDeque<>(seen);
		int[][] steps = { { 0, 1 }, { 1, 0 }, { 0, -1 }, { -1, 0 } };
		Direction[] directions = { Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST };
		while (!queue.isEmpty() && seen.size() < OPEN_GROUND) {
			Position at = queue.remove();
			for (int i = 0; i < steps.length; i++) {
				Position next = new Position(at.getX() + steps[i][0], at.getY() + steps[i][1], at.getHeight());
				// both ways: the tile itself must be one that can be stood on
				if (collision.traversable(at, directions[i]) && collision.traversable(next, directions[(i + 2) % 4]) && seen.add(next)) {
					queue.add(next);
				}
			}
		}
		return seen.size() == 1 ? 0 : seen.size();
	}

	/**
	 * Tests that each element's obelisk is on the map.
	 */
	@Test
	public void testObelisks() {
		@SuppressWarnings("unchecked")
		List<Object> obelisks = (List<Object>) ruby.runScriptlet(
				"Magic::Utility::ALL.select { |s| s.target == :object }.map { |s| s.effect[1] }");
		assertEquals(4, obelisks.size());
		for (Object id : obelisks) {
			long placed = World.getWorld().getRegionRepository().getRegions().stream().map(Region::getObjects)
					.flatMap(java.util.Collection::stream).filter(object -> object.id() == ((Number) id).intValue()).count();
			assertTrue(placed > 0, "obelisk " + id);
		}
	}

}
