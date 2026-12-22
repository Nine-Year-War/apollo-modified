package org.apollo.game.model.area;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests areas: finding those a tile is in, which one's property counts, and
 * telling listeners when a player goes from one to another.
 */
public class TestAreaMap {

	/**
	 * The map.
	 */
	private AreaMap map;

	/**
	 * A player at (100, 100).
	 */
	private Player player;

	/**
	 * What the listener was told: "-name" for an area left and "+name" for
	 * one entered.
	 */
	private List<String> heard;

	/**
	 * Creates a map that is listened to.
	 */
	@BeforeEach
	public void setUp() {
		map = new AreaMap();
		player = new Player(new PlayerCredentials("walker", "pw", 0, 0), new Position(100, 100));
		heard = new ArrayList<>();
		map.addListener((who, left, entered) -> {
			assertSame(player, who);
			left.forEach(area -> heard.add("-" + area.getName()));
			entered.forEach(area -> heard.add("+" + area.getName()));
		});
	}

	/**
	 * Adds an area of one rectangle.
	 * @param name Its name.
	 * @param properties Its properties.
	 * @param bounds Its bounds: x, y, x, y.
	 * @return The area.
	 */
	private Area add(String name, Map<String, Object> properties, int... bounds) {
		Area area = new Area(name, List.of(new Area.Bounds(bounds[0], bounds[1], bounds[2], bounds[3])), properties);
		map.add(area);
		return area;
	}

	/**
	 * Moves the player and ends the tick.
	 * @param x The x coordinate.
	 * @param y The y coordinate.
	 * @return What the listener was told.
	 */
	private List<String> walkTo(int x, int y) {
		heard.clear();
		player.setPosition(new Position(x, y));
		map.update(List.of(player));
		return heard;
	}

	/**
	 * Tests the tiles at an area's edges, inside and out, where it spans map
	 * squares.
	 */
	@Test
	public void testBounds() {
		Area area = add("area", Map.of(), 60, 60, 200, 130);
		int[][] inside = { { 60, 60 }, { 200, 130 }, { 60, 130 }, { 200, 60 }, { 63, 64 }, { 128, 100 } };
		int[][] outside = { { 59, 60 }, { 60, 59 }, { 201, 130 }, { 200, 131 }, { 0, 0 }, { 5000, 5000 } };
		for (int[] tile : inside) {
			assertEquals(List.of(area), map.at(new Position(tile[0], tile[1])), tile[0] + ", " + tile[1]);
		}
		for (int[] tile : outside) {
			assertEquals(List.of(), map.at(new Position(tile[0], tile[1])), tile[0] + ", " + tile[1]);
		}
		// off the map altogether: none, rather than an error
		assertEquals(List.of(), map.at(new Position(-1, 60)));
		assertEquals(List.of(), map.at(new Position(60, AreaMap.SIZE)));
	}

	/**
	 * Tests an area on some planes only, and one of overlapping rectangles,
	 * which is still found once.
	 */
	@Test
	public void testPlanesAndOverlap() {
		Area upstairs = new Area("upstairs", List.of(new Area.Bounds(10, 10, 20, 20, 1, 2), new Area.Bounds(15, 15, 30, 30, 1, 1)),
				Map.of());
		map.add(upstairs);
		assertEquals(List.of(), map.at(new Position(16, 16, 0)));
		assertEquals(List.of(upstairs), map.at(new Position(16, 16, 1)));
		assertEquals(List.of(upstairs), map.at(new Position(16, 16, 2)));
		assertEquals(List.of(), map.at(new Position(25, 25, 2)));
		assertEquals(List.of(), map.at(new Position(16, 16, 3)));
	}

	/**
	 * Tests rectangles that make no sense, a name used twice and an area with
	 * no tiles.
	 */
	@Test
	public void testRejected() {
		assertThrows(IllegalArgumentException.class, () -> new Area.Bounds(20, 10, 10, 20));
		assertThrows(IllegalArgumentException.class, () -> new Area.Bounds(-1, 10, 10, 20));
		assertThrows(IllegalArgumentException.class, () -> new Area.Bounds(10, 10, AreaMap.SIZE, 20));
		assertThrows(IllegalArgumentException.class, () -> new Area.Bounds(10, 10, 20, 20, 2, 1));
		assertThrows(IllegalArgumentException.class, () -> new Area("nowhere", List.of(), Map.of()));
		add("twice", Map.of(), 10, 10, 20, 20);
		assertThrows(IllegalArgumentException.class, () -> add("twice", Map.of(), 30, 30, 40, 40));
		assertEquals(List.of(), map.at(new Position(35, 35)));
	}

	/**
	 * Tests properties where areas overlap: the last one added that has the
	 * property decides, and one without it says nothing.
	 */
	@Test
	public void testProperties() {
		add("wild", Map.of("multi", true, "overlay", 197L), 0, 0, 100, 100);
		add("arena", Map.of("multi", false), 40, 40, 60, 60);
		add("garden", Map.of("flowers", "many"), 50, 50, 55, 55);

		Position wild = new Position(10, 10), arena = new Position(45, 45), garden = new Position(52, 52);
		assertTrue(map.is(wild, "multi"));
		assertFalse(map.is(arena, "multi"));
		assertFalse(map.is(garden, "multi"));
		assertEquals(197L, map.get(garden, "overlay"));
		assertEquals("many", map.get(garden, "flowers"));
		assertFalse(map.is(garden, "flowers"), "only true is true");
		assertNull(map.get(wild, "flowers"));
		assertNull(map.get(new Position(500, 500), "multi"));
	}

	/**
	 * Tests walking in and out: told once each way, not again while standing
	 * still or moving within, and both ways at once going from one to another.
	 */
	@Test
	public void testListener() {
		add("west", Map.of(), 100, 100, 109, 109);
		add("east", Map.of(), 110, 100, 119, 109);
		add("both", Map.of(), 105, 100, 114, 109);

		assertEquals(List.of("+west"), walkTo(100, 100));
		assertEquals(List.of(), walkTo(101, 100));
		assertEquals(List.of("+both"), walkTo(109, 100));
		assertEquals(List.of("-west", "+east"), walkTo(110, 100));
		assertEquals(List.of("east", "both"), player.getAreas().stream().map(Area::getName).toList());
		assertEquals(List.of("-east", "-both"), walkTo(3000, 3000));
		assertEquals(List.of(), player.getAreas());
	}

	/**
	 * Tests areas that come and go round a player standing still.
	 */
	@Test
	public void testAreasChange() {
		assertEquals(List.of(), walkTo(100, 100));
		Area area = add("instance", Map.of("multi", true), 90, 90, 110, 110);
		map.update(List.of(player));
		assertEquals(List.of("+instance"), heard);

		heard.clear();
		assertTrue(map.remove(area));
		assertFalse(map.is(player.getPosition(), "multi"));
		map.update(List.of(player));
		assertEquals(List.of("-instance"), heard);
		assertFalse(map.remove(area), "it has gone already");
		assertNull(map.find("instance"));
		assertTrue(map.getAreas().isEmpty());
	}

	/**
	 * Tests a player leaving the world: out of every area, once.
	 */
	@Test
	public void testLeave() {
		add("arena", Map.of(), 90, 90, 110, 110);
		walkTo(100, 100);
		heard.clear();
		map.leave(player);
		map.leave(player);
		assertEquals(List.of("-arena"), heard);
	}

	/**
	 * Tests a listener that fails: the others still hear.
	 */
	@Test
	public void testFailingListener() {
		AreaMap failing = new AreaMap();
		List<String> told = new ArrayList<>();
		AreaListener bad = (who, left, entered) -> {
			throw new IllegalStateException("a plugin's mistake");
		};
		failing.addListener(bad);
		failing.addListener((who, left, entered) -> told.add("told"));
		failing.add(new Area("area", List.of(new Area.Bounds(90, 90, 110, 110)), Map.of()));
		failing.update(List.of(player));
		assertEquals(List.of("told"), told);
	}

}
