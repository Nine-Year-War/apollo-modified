package org.apollo.plugins;

import static org.apollo.plugins.CombatHarness.ARROWS;
import static org.apollo.plugins.CombatHarness.WEAPON;
import static org.apollo.plugins.CombatHarness.messages;
import static org.apollo.plugins.CombatHarness.sent;
import static org.apollo.plugins.CombatHarness.wield;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.apollo.game.event.handler.impl.WalkEventHandler;
import org.apollo.game.event.impl.OpenDialogueEvent;
import org.apollo.game.event.impl.SetInterfaceHiddenEvent;
import org.apollo.game.event.impl.SetInterfaceTextEvent;
import org.apollo.game.event.impl.SetPlayerActionEvent;
import org.apollo.game.event.impl.WalkEvent;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.Skill;
import org.apollo.game.model.World;
import org.apollo.game.model.area.AreaMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests the Wilderness's edge: fights that end when either player steps over
 * it, the "Attack" option that comes and goes with it, and the warning to
 * those about to walk in. Its first tile is at y 3520.
 */
public class TestWilderness {

	/**
	 * The southernmost row of the Wilderness, and the row before it.
	 */
	private static final int INSIDE = 3520, OUTSIDE = 3519;

	/**
	 * The warning's window, and the question that follows it.
	 */
	private static final int WINDOW = 1908, QUESTION = 2469;

	/**
	 * The attacker just inside the Wilderness, and the target next to them.
	 */
	private CombatHarness fight;

	/**
	 * Puts two players of level 99 at the edge, with player combat only in the
	 * Wilderness.
	 * @throws IOException if a script cannot be read.
	 */
	@BeforeEach
	public void start() throws IOException {
		World.getWorld().getRegionRepository().createSquare(48, 54);
		World.getWorld().getRegionRepository().createSquare(48, 55);
		fight = new CombatHarness(new Position(3100, INSIDE), new Position(3101, INSIDE));
		ruby("Combat.pvp_everywhere = false");
		for (Player player : List.of(fight.attacker, fight.target)) {
			for (int skill = 0; skill < player.getSkillSet().size(); skill++) {
				player.getSkillSet().setSkill(skill, new Skill(13034431, 99, 99));
			}
		}
		fight.see();
	}

	/**
	 * Puts everything back.
	 */
	@AfterEach
	public void end() {
		ruby("Combat.pvp_everywhere = true");
		fight.close();
	}

	/**
	 * Evaluates a Ruby expression.
	 * @param script The expression.
	 * @return Its value.
	 */
	private Object ruby(String script) {
		return fight.ruby.runScriptlet(script);
	}

	/**
	 * Sets which of the two takes their turn first. To be done right before
	 * the tick it matters in: the game swaps them itself now and then.
	 * @param first The player.
	 * @param second The other.
	 */
	private static void turns(Player first, Player second) {
		while (first.getPid() > second.getPid()) {
			World.getWorld().getPidOrder().swap();
		}
	}

	/**
	 * Tests a target who steps out of the Wilderness on the tick the next blow
	 * is due. If their turn comes first they are already out, and safe; if
	 * not, the blow lands as they leave. Either way the fight is over.
	 */
	@Test
	public void testTargetStepsOut() {
		for (boolean targetFirst : new boolean[] { true, false }) {
			fight.attacker.setPosition(new Position(3100, INSIDE));
			fight.target.setPosition(new Position(3101, INSIDE));
			fight.ticks(10);
			long clicked = fight.tick(true);
			assertEquals(clicked, fight.lastAttack());
			fight.ticks(3);
			messages(fight.attacker);

			turns(targetFirst ? fight.target : fight.attacker, targetFirst ? fight.attacker : fight.target);
			fight.target.getWalkingQueue().addFirstStep(new Position(3101, OUTSIDE));
			long left = fight.tick(false);
			assertEquals(new Position(3101, OUTSIDE), fight.target.getPosition());
			assertEquals(targetFirst ? clicked : left, fight.lastAttack());
			fight.ticks(6);
			assertFalse(fight.fighting());
			assertEquals(targetFirst ? clicked : left, fight.lastAttack());
			assertEquals(List.of("That player is not in the Wilderness."), messages(fight.attacker), "told once");
		}
	}

	/**
	 * Tests an attacker whose own step takes them out: they do not get a blow
	 * in from where it ends.
	 */
	@Test
	public void testAttackerStepsOut() {
		fight.tick(true);
		long attacked = fight.lastAttack();
		fight.ticks(3);
		messages(fight.attacker);
		fight.attacker.setPosition(new Position(3100, OUTSIDE));
		fight.ticks(3);
		assertEquals(attacked, fight.lastAttack());
		assertFalse(fight.fighting());
		assertEquals(List.of("You can't attack players outside the Wilderness."), messages(fight.attacker));

		assertEquals("You can't attack players outside the Wilderness.",
				ruby("Combat::Rules.place_refusal($attacker, $target, Position.new(3100, 3519), Position.new(3101, 3520))"));
		assertNull(ruby("Combat::Rules.place_refusal($attacker, $target, Position.new(3100, 3520), Position.new(3101, 3520))"));
	}

	/**
	 * Tests an arrow in the air when its target steps out: it lands, but the
	 * target, who fights back by themselves, does not try to from outside.
	 */
	@Test
	public void testHitsInTheAirLand() {
		ruby("Combat::Weapons.profile(841, 'Shortbow'); Combat::State.set($target, Combat::State::AUTO_RETALIATE, true)");
		wield(fight.attacker, WEAPON, 841, 1);
		wield(fight.attacker, ARROWS, 882, 10);
		fight.target.setPosition(new Position(3105, INSIDE));
		fight.tick(true);
		assertEquals(1, fight.pending());

		messages(fight.target);
		fight.target.setPosition(new Position(3105, OUTSIDE));
		fight.ticks(6);
		assertEquals(0, fight.pending());
		assertTrue(((Number) ruby("Combat::State.get($target, Combat::State::LAST_HIT_TICK, -1)")).longValue() > 0, "it landed");
		assertNull(fight.target.getAction());
		assertEquals(List.of(), messages(fight.target));
		assertFalse(fight.fighting());
	}

	/**
	 * Tests Retribution over the edge: a player who dies of a hit from before
	 * they stepped out does not strike back at a killer inside.
	 */
	@Test
	public void testNoRetributionOverTheEdge() {
		ruby("Combat.define_singleton_method(:rand) { |range| range.max }");
		try {
			fight.target.setPosition(new Position(3101, OUTSIDE));
			ruby("Combat.strike_back($target, $attacker, 24)");
			assertEquals(99, fight.attacker.getSkillSet().getSkill(Skill.HITPOINTS).getCurrentLevel());
			fight.target.setPosition(new Position(3101, INSIDE));
			ruby("Combat.strike_back($target, $attacker, 24)");
			assertEquals(75, fight.attacker.getSkillSet().getSkill(Skill.HITPOINTS).getCurrentLevel());
		} finally {
			ruby("Combat.singleton_class.remove_method(:rand)");
		}
	}

	/**
	 * Tests the "Attack" option: there in the Wilderness and in arenas, and
	 * nowhere else; sent only when it changes; and everywhere, but for safe
	 * spots, whilst player combat is.
	 */
	@Test
	public void testAttackOption() {
		Player player = fight.target;
		player.setPosition(new Position(3101, OUTSIDE));
		sent(player);
		ruby("Combat::AttackOption.update($target)"); // logging in
		assertEquals(List.of("none"), options(player));
		assertEquals(List.of("Attack"), moveTo(player, 3101, INSIDE));
		assertEquals(List.of(), moveTo(player, 3102, INSIDE));
		assertEquals(List.of(), moveTo(player, 3230, 3860), "multi-way, but still the Wilderness");
		assertEquals(List.of(), moveTo(player, 3086, 9932), "its dungeons");
		assertEquals(List.of("none"), moveTo(player, 3222, 3222));

		AreaMap map = World.getWorld().getAreaMap();
		try {
			ruby("Areas.define(:arena, [[3222, 3222, 3224, 3224]], pvp: true); Areas.define(:lobby, [[3224, 3222, 3224, 3224]], pvp: false)");
			assertEquals(List.of("Attack"), moveTo(player, 3222, 3222));
			assertEquals(List.of("none"), moveTo(player, 3224, 3222));
			ruby("Combat.pvp_everywhere = true; Combat::AttackOption.update($target)");
			assertEquals(List.of(), options(player), "a safe spot still");
			assertEquals(List.of("Attack"), moveTo(player, 3226, 3222));
			ruby("Combat.pvp_everywhere = false; Combat::AttackOption.update($target)");
			assertEquals(List.of("none"), options(player));
		} finally {
			map.remove(map.find("arena"));
			map.remove(map.find("lobby"));
		}
	}

	/**
	 * Moves a player and ends the tick.
	 * @param player The player.
	 * @param x The x coordinate.
	 * @param y The y coordinate.
	 * @return The attack options their client was sent.
	 */
	private static List<String> moveTo(Player player, int x, int y) {
		player.setPosition(new Position(x, y));
		World.getWorld().getAreaMap().update(List.of(player));
		return options(player);
	}

	/**
	 * Takes the right-click options a player's client was sent.
	 * @param player The player.
	 * @return Their texts, "none" for one taken away.
	 */
	private static List<String> options(Player player) {
		List<String> options = new ArrayList<>();
		sent(player).stream().filter(SetPlayerActionEvent.class::isInstance).map(SetPlayerActionEvent.class::cast)
				.forEach(event -> options.add(event.getText() == null ? "none" : event.getText()));
		return options;
	}

	/**
	 * Clicks to walk, as the client does.
	 * @param tiles The corners of the path.
	 */
	private void walk(Position... tiles) {
		new WalkEventHandler().handle(null, fight.attacker, new WalkEvent(tiles, false));
		ruby("Wilderness::Warning.walked($attacker)");
	}

	/**
	 * Closes the window that is open, by its button.
	 */
	private void closeWindow() {
		fight.attacker.getInterfaceSet().interfaceClosed();
		fight.tick(false);
	}

	/**
	 * Gets whether the attacker has an interface open.
	 * @param id The interface.
	 * @return {@code true} if so.
	 */
	private boolean open(int id) {
		return fight.attacker.getInterfaceSet().contains(id);
	}

	/**
	 * Tests walking in: the player stops before the edge and is warned, closing
	 * the window asks them, and going in takes them where they clicked. The
	 * next time they are warned again.
	 */
	@Test
	public void testWarning() {
		Player player = fight.attacker;
		for (int time = 0; time < 2; time++) {
			player.setPosition(new Position(3100, 3517));
			walk(new Position(3100, 3518), new Position(3100, 3522), new Position(3103, 3522));
			fight.ticks(2);
			assertEquals(new Position(3100, OUTSIDE), player.getPosition());
			assertFalse(open(WINDOW), "not before they are there");
			fight.ticks(4);
			assertEquals(new Position(3100, OUTSIDE), player.getPosition());
			assertTrue(open(WINDOW));

			closeWindow();
			assertTrue(open(QUESTION));
			ruby("Wilderness::Warning.answered($attacker, true)");
			assertFalse(player.getInterfaceSet().isOpen());
			fight.ticks(10);
			assertEquals(new Position(3103, 3522), player.getPosition(), "on to where they clicked");
			assertFalse(player.getInterfaceSet().isOpen());
		}
	}

	/**
	 * Tests the other two answers: staying, and never being asked again.
	 */
	@Test
	public void testWarningAnswers() {
		Player player = fight.attacker;
		player.setPosition(new Position(3100, OUTSIDE));
		walk(new Position(3100, INSIDE));
		fight.tick(false);
		assertTrue(open(WINDOW), "already at the edge");
		ruby("Wilderness::Warning.answered($attacker, true, true)"); // not asked yet
		assertTrue(open(WINDOW));
		closeWindow();
		ruby("Wilderness::Warning.answered($attacker, false)");
		assertFalse(player.getInterfaceSet().isOpen());
		fight.ticks(3);
		assertEquals(new Position(3100, OUTSIDE), player.getPosition());
		ruby("Wilderness::Warning.answered($attacker, true)"); // the question has gone
		fight.ticks(3);
		assertEquals(new Position(3100, OUTSIDE), player.getPosition());

		walk(new Position(3100, INSIDE));
		fight.tick(false);
		closeWindow();
		ruby("Wilderness::Warning.answered($attacker, true, true)");
		fight.ticks(2);
		assertEquals(new Position(3100, INSIDE), player.getPosition());

		player.setPosition(new Position(3100, 3517));
		walk(new Position(3100, 3518), new Position(3100, 3523));
		fight.ticks(8);
		assertEquals(new Position(3100, 3523), player.getPosition());
		assertFalse(player.getInterfaceSet().isOpen());
	}

	/**
	 * Tests what does without a warning: walking about outside, inside, and
	 * out; and changing one's mind on the way, or being teleported from it.
	 */
	@Test
	public void testNoWarning() {
		Player player = fight.attacker;
		walk(new Position(3100, OUTSIDE), new Position(3103, OUTSIDE), new Position(3103, INSIDE)); // out and in again
		fight.ticks(8);
		assertEquals(new Position(3103, INSIDE), player.getPosition());
		walk(new Position(3103, 3515));
		fight.ticks(8);
		assertEquals(new Position(3103, 3515), player.getPosition());
		assertFalse(player.getInterfaceSet().isOpen());

		walk(new Position(3103, 3516), new Position(3103, 3525));
		fight.tick(false);
		walk(new Position(3103, OUTSIDE)); // to the very tile, but no further
		fight.ticks(8);
		assertEquals(new Position(3103, OUTSIDE), player.getPosition());
		assertFalse(player.getInterfaceSet().isOpen(), "they changed their mind");

		player.setPosition(new Position(3103, 3510));
		walk(new Position(3103, 3511), new Position(3103, 3525));
		fight.tick(false);
		player.teleport(new Position(3222, 3222));
		fight.ticks(8);
		assertFalse(player.getInterfaceSet().isOpen(), "gone from there");
	}

	/**
	 * Tests walking away from the window and from the question: neither is
	 * left open, and an answer that comes too late means nothing.
	 */
	@Test
	public void testWalkingAwayFromTheWarning() {
		Player player = fight.attacker;
		for (boolean asked : new boolean[] { false, true }) {
			player.setPosition(new Position(3100, OUTSIDE));
			walk(new Position(3100, INSIDE));
			fight.tick(false);
			if (asked) {
				closeWindow();
			}
			walk(new Position(3100, 3516));
			fight.tick(false);
			assertFalse(player.getInterfaceSet().isOpen());
			ruby("Wilderness::Warning.answered($attacker, true, true)");
			fight.ticks(6);
			assertEquals(new Position(3100, 3516), player.getPosition());
		}
		assertNull(player.getAttribute("wilderness.warning_off"));
	}

	/**
	 * Tests other interfaces taking the warning's place: closing them does not
	 * bring up the question, and their buttons do not answer it.
	 */
	@Test
	public void testOtherInterfacesInstead() {
		Player player = fight.attacker;
		player.setPosition(new Position(3100, OUTSIDE));
		walk(new Position(3100, INSIDE));
		fight.tick(false);
		player.getInterfaceSet().openWindow(5292); // instead of the window
		fight.tick(false);
		assertTrue(open(5292), "left alone");
		closeWindow();
		assertFalse(player.getInterfaceSet().isOpen());

		walk(new Position(3100, INSIDE));
		fight.tick(false);
		closeWindow();
		assertTrue(open(QUESTION));
		player.getInterfaceSet().openDialogue(QUESTION); // another, which looks the same
		ruby("Wilderness::Warning.answered($attacker, true, true)");
		fight.ticks(2);
		assertTrue(open(QUESTION));
		assertEquals(new Position(3100, OUTSIDE), player.getPosition());
		assertNull(player.getAttribute("wilderness.warning_off"));
	}

	/**
	 * Tests a player who is elsewhere by the time they answer the question, is
	 * about to be teleported, or has died: an answer closes it, but takes them
	 * nowhere.
	 */
	@Test
	public void testAnswersFromElsewhere() {
		Player player = fight.attacker;
		for (String why : List.of("teleported", "upstairs", "busy", "dead")) {
			player.setPosition(new Position(3100, OUTSIDE));
			walk(new Position(3100, INSIDE));
			fight.tick(false);
			closeWindow();
			assertTrue(open(QUESTION));
			switch (why) {
			case "teleported" -> player.setPosition(new Position(3222, 3222));
			case "upstairs" -> player.setPosition(new Position(3100, OUTSIDE, 1));
			case "busy" -> player.setBusyUntil(World.getWorld().getTick() + 10);
			default -> player.getSkillSet().setSkill(Skill.HITPOINTS, new Skill(13034431, 0, 99));
			}
			Position before = player.getPosition();
			ruby("Wilderness::Warning.answered($attacker, true)");
			fight.ticks(2);
			assertFalse(player.getInterfaceSet().isOpen(), why);
			assertEquals(before, player.getPosition(), why);
			player.setBusyUntil(0);
		}
	}

	/**
	 * Tests a click that leads nowhere whilst the window is open: it does not
	 * close it, so the question still follows.
	 */
	@Test
	public void testClickingTheSameTile() {
		fight.attacker.setPosition(new Position(3100, OUTSIDE));
		walk(new Position(3100, INSIDE));
		fight.tick(false);
		walk(new Position(3100, OUTSIDE));
		assertTrue(open(WINDOW));
		closeWindow();
		assertTrue(open(QUESTION));
	}

	/**
	 * Tests how the question is laid out: its title is wider than the space
	 * between the swords the client shows at first, so the pair further apart
	 * is shown instead, before the question opens and is drawn.
	 */
	@Test
	public void testQuestionLayout() {
		Player player = fight.attacker;
		player.setPosition(new Position(3100, OUTSIDE));
		walk(new Position(3100, INSIDE));
		fight.tick(false);
		sent(player);
		closeWindow();
		List<String> sent = new ArrayList<>();
		for (Object event : sent(player)) {
			switch (event) {
			case SetInterfaceHiddenEvent hidden -> sent.add((hidden.isHidden() ? "hide " : "show ") + hidden.getInterfaceId());
			case SetInterfaceTextEvent text -> sent.add("text " + text.getInterfaceId());
			case OpenDialogueEvent dialogue -> sent.add("open " + dialogue.getInterfaceId());
			default -> { }
			}
		}
		assertEquals(List.of("hide 2476", "show 2479", "text 2470", "text 2471", "text 2472", "text 2473", "open 2469"), sent);
	}

	/**
	 * Teleports the attacker, as anything but a spell does.
	 * @param y The y coordinate to go to, at x 3100.
	 */
	private void teleport(int y) {
		ruby("Magic::Teleports.teleport($attacker, Position.new(3100, " + y + "))");
	}

	/**
	 * Tests teleporting in: the same warning and question, where the player
	 * stands, and only then the teleport.
	 */
	@Test
	public void testTeleportWarning() {
		World.getWorld().getRegionRepository().createSquare(48, 56);
		Player player = fight.attacker;
		Position start = new Position(3100, 3510);
		for (boolean goIn : new boolean[] { false, true }) {
			player.setPosition(start);
			player.getInterfaceSet().openWindow(5292); // a bank, say, closes as for any teleport
			player.getWalkingQueue().addFirstStep(new Position(3090, 3510)); // and they stop walking
			teleport(3600);
			assertFalse(player.isBusy());
			fight.tick(false);
			assertTrue(open(WINDOW));
			closeWindow();
			assertTrue(open(QUESTION));
			ruby("Wilderness::Warning.answered($attacker, " + goIn + ")");
			assertFalse(player.getInterfaceSet().isOpen());
			assertEquals(goIn, player.isBusy());
			fight.ticks(6);
			if (goIn) {
				assertTrue(Math.abs(player.getPosition().getY() - 3600) <= 2, player.getPosition().toString());
			} else {
				assertEquals(start, player.getPosition());
			}
			assertFalse(player.getInterfaceSet().isOpen());
		}
	}

	/**
	 * Tests teleports nobody is warned of: out of the Wilderness, about
	 * outside, from one part of it to another, and once they have said not to
	 * be.
	 */
	@Test
	public void testTeleportsWithoutWarning() {
		Player player = fight.attacker;
		for (int[] trip : new int[][] { { INSIDE, 3480 }, { 3510, 3480 }, { INSIDE, 3600 } }) {
			player.setPosition(new Position(3100, trip[0]));
			teleport(trip[1]);
			assertTrue(player.isBusy(), trip[0] + " to " + trip[1]);
			fight.ticks(6);
		}
		player.setPosition(new Position(3100, 3510));
		teleport(3600);
		fight.tick(false);
		closeWindow();
		ruby("Wilderness::Warning.answered($attacker, true, true)");
		fight.ticks(6);
		player.setPosition(new Position(3100, 3510));
		teleport(3600);
		assertTrue(player.isBusy());
		fight.ticks(6);
	}

	/**
	 * Tests walking off from the warning of a teleport: it does not happen.
	 */
	@Test
	public void testWalkingAwayFromATeleport() {
		Player player = fight.attacker;
		player.setPosition(new Position(3100, 3510));
		teleport(3600);
		fight.tick(false);
		closeWindow();
		walk(new Position(3100, 3508));
		ruby("Wilderness::Warning.answered($attacker, true)");
		fight.ticks(6);
		assertEquals(new Position(3100, 3508), player.getPosition());
	}

	/**
	 * Tests being refused a teleport by the time the question is answered.
	 */
	@Test
	public void testTeleportRefusedByThen() {
		Player player = fight.attacker;
		player.setPosition(new Position(3100, 3510));
		teleport(3600);
		fight.tick(false);
		closeWindow();
		ruby("Combat::Magic.teleblock($attacker, 100)");
		messages(player);
		ruby("Wilderness::Warning.answered($attacker, true)");
		assertFalse(player.isBusy());
		assertEquals(List.of("A teleport block has been cast on you!"), messages(player));
	}

	/**
	 * Tests the way in underground, where the Wilderness starts at y 9920.
	 */
	@Test
	public void testWarningUnderground() {
		World.getWorld().getRegionRepository().createSquare(48, 154);
		World.getWorld().getRegionRepository().createSquare(48, 155);
		fight.attacker.setPosition(new Position(3132, 9918));
		walk(new Position(3132, 9919), new Position(3132, 9925));
		fight.ticks(4);
		assertEquals(new Position(3132, 9919), fight.attacker.getPosition());
		assertTrue(open(WINDOW));
	}

}
