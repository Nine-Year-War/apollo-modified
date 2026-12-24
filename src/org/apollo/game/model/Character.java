package org.apollo.game.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.game.action.Action;
import org.apollo.game.event.Event;
import org.apollo.game.event.impl.ServerMessageEvent;
import org.apollo.game.model.Inventory.StackMode;
import org.apollo.game.sync.block.HitBlock;
import org.apollo.game.sync.block.HitUpdateBlock;
import org.apollo.game.sync.block.InteractingCharacterBlock;
import org.apollo.game.sync.block.SecondaryHitUpdateBlock;
import org.apollo.game.sync.block.SynchronizationBlock;
import org.apollo.game.sync.block.SynchronizationBlockSet;
import org.apollo.util.CharacterRepository;

/**
 * A {@link Character} is a living creature in the world, such as a player or
 * NPC.
 * @author Graham
 */
public abstract class Character {

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(Character.class.getName());

	/**
	 * The index of this character in the {@link CharacterRepository} it
	 * belongs to.
	 */
	private int index = -1;

	/**
	 * Teleportation flag.
	 */
	private boolean teleporting = false;

	/**
	 * The walking queue.
	 */
	private final WalkingQueue walkingQueue = new WalkingQueue(this);

	/**
	 * The first direction.
	 */
	private Direction firstDirection = Direction.NONE;

	/**
	 * The second direction.
	 */
	private Direction secondDirection = Direction.NONE;

	/**
	 * The current position of this character.
	 */
	private Position position;

	/**
	 * A list of local players.
	 */
	private final List<Player> localPlayers = new ArrayList<Player>(); // TODO make a specialized collection?

	/**
	 * A set of {@link SynchronizationBlock}s.
	 */
	private SynchronizationBlockSet blockSet = new SynchronizationBlockSet();

	/**
	 * The character's current action.
	 */
	private Action<?> action; // TODO

	/**
	 * The character's inventory.
	 */
	private final Inventory inventory = new Inventory(InventoryConstants.INVENTORY_CAPACITY);

	/**
	 * The character's equipment.
	 */
	private final Inventory equipment = new Inventory(InventoryConstants.EQUIPMENT_CAPACITY, StackMode.STACK_ALWAYS);

	/**
	 * The character's bank.
	 */
	private final Inventory bank = new Inventory(InventoryConstants.BANK_CAPACITY, StackMode.STACK_ALWAYS);

	/**
	 * The character's skill set.
	 */
	private final SkillSet skillSet = new SkillSet();

	/**
	 * Attributes, which plugins use to keep per-character state (e.g. combat
	 * timers). They last until the character leaves the world, except those
	 * registered with {@link SavedAttributes}, which are saved with a player.
	 * They are only accessed from the game thread.
	 */
	private final Map<String, Object> attributes = new HashMap<>();

	/**
	 * The first tick this character is held still on, and the first tick it
	 * may move again (see {@link #holdMovement(long, long)}).
	 */
	private long holdFrom, holdUntil;

	/**
	 * The first tick this character may act again (see {@link
	 * #setBusyUntil(long)}).
	 */
	private long busyUntil;

	/**
	 * Creates a new character with the specified initial position.
	 * @param position The initial position of this character.
	 */
	// The walking queue holds a reference to this character by design; it is
	// not used until construction has completed.
	@SuppressWarnings("this-escape")
	public Character(Position position) {
		this.position = position;
	}

	/**
	 * Gets the character's inventory.
	 * @return The character's inventory.
	 */
	public Inventory getInventory() {
		return inventory;
	}

	/**
	 * Gets the character's equipment.
	 * @return The character's equipment.
	 */
	public Inventory getEquipment() {
		return equipment;
	}

	/**
	 * Gets the character's bank.
	 * @return The character's bank.
	 */
	public Inventory getBank() {
		return bank;
	}

	/**
	 * Gets the local player list.
	 * @return The local player list.
	 */
	public List<Player> getLocalPlayerList() {
		return localPlayers;
	}

	/**
	 * Checks if this player is currently teleporting.
	 * @return {@code true} if so, {@code false} if not.
	 */
	public boolean isTeleporting() {
		return teleporting;
	}

	/**
	 * Sets the teleporting flag.
	 * @param teleporting {@code true} if the player is teleporting,
	 * {@code false} if not.
	 */
	public void setTeleporting(boolean teleporting) {
		this.teleporting = teleporting;
	}

	/**
	 * Gets the walking queue.
	 * @return The walking queue.
	 */
	public WalkingQueue getWalkingQueue() {
		return walkingQueue;
	}

	/**
	 * Gets whether this character may take a second step this tick. Called
	 * by the walking queue, only when there is a second step to take.
	 * @param runningPath {@code true} if the path being walked is one to run.
	 * @return {@code true} if it may run.
	 */
	boolean mayRun(boolean runningPath) {
		return runningPath;
	}

	/**
	 * Called by the walking queue every tick, after the character has moved
	 * (or not).
	 * @param ran {@code true} if it took two steps.
	 */
	void moved(boolean ran) {

	}

	/**
	 * Holds this character where it stands from one tick until another, as a
	 * freezing spell or a stun does. While held, its walking queue does not
	 * move it: steps added (by its client or by the server) are dropped, not
	 * walked once the hold ends, and {@link WalkingQueue#getNextPosition()} is
	 * where it stands. A hold that overlaps one already set lengthens it.
	 * @param from The first tick it cannot move on (the current one to hold it
	 *     at once, the next one to let a step already queued this tick happen).
	 * @param until The first tick it can move on again.
	 */
	public void holdMovement(long from, long until) {
		if (holdUntil <= World.getWorld().getTick()) {
			holdFrom = from;
			holdUntil = until;
		} else {
			holdFrom = Math.min(holdFrom, from);
			holdUntil = Math.max(holdUntil, until);
		}
	}

	/**
	 * Lets this character move again at once (on respawning, say).
	 */
	public void releaseMovement() {
		holdFrom = holdUntil = 0;
	}

	/**
	 * Checks if this character is held still this tick.
	 * @return {@code true} if it cannot move.
	 */
	public boolean isMovementHeld() {
		long tick = World.getWorld().getTick();
		return tick >= holdFrom && tick < holdUntil;
	}

	/**
	 * Keeps this character busy with something it cannot break off, such as
	 * teleporting, until a tick. Meanwhile what its client asks for is ignored
	 * (all but buttons and chat: see {@code GameSession}), and content that
	 * would make it act should leave it alone. It can still be moved, and
	 * hurt: {@link #holdMovement(long, long)} keeps it where it is.
	 * @param tick The first tick it may act again, or 0 to let it at once.
	 */
	public void setBusyUntil(long tick) {
		busyUntil = tick;
	}

	/**
	 * Checks if this character is busy this tick.
	 * @return {@code true} if it cannot act.
	 */
	public boolean isBusy() {
		return World.getWorld().getTick() < busyUntil;
	}

	/**
	 * Sets the next directions for this character.
	 * @param first The first direction.
	 * @param second The second direction.
	 */
	public void setDirections(Direction first, Direction second) {
		this.firstDirection = first;
		this.secondDirection = second;
	}

	/**
	 * Gets the first direction.
	 * @return The first direction.
	 */
	public Direction getFirstDirection() {
		return firstDirection;
	}

	/**
	 * Gets the second direction.
	 * @return The second direction.
	 */
	public Direction getSecondDirection() {
		return secondDirection;
	}

	/**
	 * Gets the directions as an array.
	 * @return A zero, one or two element array containing the directions (in
	 * order).
	 */
	public Direction[] getDirections() {
		if (firstDirection != Direction.NONE) {
			if (secondDirection != Direction.NONE) {
				return new Direction[] { firstDirection, secondDirection };
			} else {
				return new Direction[] { firstDirection };
			}
		} else {
			return Direction.EMPTY_DIRECTION_ARRAY;
		}
	}

	/**
	 * Gets the position of this character.
	 * @return The position of this character.
	 */
	public Position getPosition() {
		return position;
	}

	/**
	 * Sets the position of this character.
	 * @param position The position of this character.
	 */
	public void setPosition(Position position) {
		this.position = position;
	}

	/**
	 * Checks if this character is active.
	 * @return {@code true} if so, {@code false} if not.
	 */
	public boolean isActive() {
		return index != -1;
	}

	/**
	 * Gets the index of this character.
	 * @return The index of this character.
	 */
	public int getIndex() {
		synchronized (this) {
			return index;
		}
	}

	/**
	 * Sets the index of this character.
	 * @param index The index of this character.
	 */
	public void setIndex(int index) {
		synchronized (this) {
			this.index = index;
		}
	}

	/**
	 * Gets the {@link SynchronizationBlockSet}.
	 * @return The block set.
	 */
	public SynchronizationBlockSet getBlockSet() {
		return blockSet;
	}

	/**
	 * Resets the block set.
	 */
	public void resetBlockSet() {
		blockSet = new SynchronizationBlockSet();
	}

	/**
	 * Sends an {@link Event} to either:
	 * <ul>
	 *   <li>The client if this {@link Character} is a {@link Player}.</li>
	 *   <li>The AI routines if this {@link Character} is an NPC</li>
	 * </ul>
	 * @param event The event.
	 */
	public abstract void send(Event event);

	/**
	 * Teleports this character to the specified position, setting the
	 * appropriate flags and clearing the walking queue.
	 * @param position The position.
	 */
	public void teleport(Position position) {
		this.teleporting = true;
		this.position = position;
		this.walkingQueue.clear();
		this.stopAction(); // TODO do it on any movement is a must.. walking queue perhaps?
	}

	/**
	 * Plays the specified animation.
	 * @param animation The animation.
	 */
	public void playAnimation(Animation animation) {
		blockSet.add(SynchronizationBlock.createAnimationBlock(animation));
	}

	/**
	 * Stops the current animation.
	 */
	public void stopAnimation() {
		playAnimation(Animation.STOP_ANIMATION);
	}

	/**
	 * Plays the specified graphic.
	 * @param graphic The graphic.
	 */
	public void playGraphic(Graphic graphic) {
		blockSet.add(SynchronizationBlock.createGraphicBlock(graphic));
	}

	/**
	 * Makes this character say something, shown over its head as if it had
	 * been typed.
	 * @param text The text.
	 */
	public void forceChat(String text) {
		blockSet.add(SynchronizationBlock.createForceChatBlock(text));
	}

	/**
	 * Stops the current graphic.
	 */
	public void stopGraphic() {
		playGraphic(Graphic.STOP_GRAPHIC);
	}

	/**
	 * Gets the character's skill set.
	 * @return The character's skill set.
	 */
	public SkillSet getSkillSet() {
		return skillSet;
	}

	/**
	 * Starts a new action, stopping the current one if it exists.
	 * @param action The new action.
	 * @return A flag indicating if the action was started.
	 */
	public boolean startAction(Action<?> action) {
		if (this.action != null) {
			if (this.action.equals(action)) {
				return false;
			}
			stopAction();
		}
		this.action = action;
		World.getWorld().schedule(action);
		return true; // TODO maybe this should be incorporated into the action class itself?
	}

	/**
	 * Gets the character's current action.
	 * @return The action, or {@code null} if the character is idle.
	 */
	public Action<?> getAction() {
		return action;
	}

	/**
	 * Stops the current action.
	 */
	public void stopAction() {
		Action<?> stopped = action;
		action = null; // first: the character is free whatever stopping it does
		if (stopped != null) {
			try {
				stopped.stop();
			} catch (Throwable t) {
				logger.log(Level.SEVERE, "Error stopping " + stopped.getClass().getName() + " of " + this + ".", t);
			}
		}
	}

	/**
	 * Turns the character to face the specified position.
	 * @param position The position to face.
	 */
	public void turnTo(Position position) {
		blockSet.add(SynchronizationBlock.createTurnToPositionBlock(position));
	}

	/**
	 * Gets an attribute.
	 * @param name The attribute's name.
	 * @return The value, or {@code null} if it is not set.
	 */
	public Object getAttribute(String name) {
		return attributes.get(name);
	}

	/**
	 * Sets an attribute.
	 * @param name The attribute's name.
	 * @param value The value, or {@code null} to remove the attribute.
	 */
	public void setAttribute(String name, Object value) {
		if (value == null) {
			attributes.remove(name);
		} else {
			attributes.put(name, value);
		}
	}

	/**
	 * Removes an attribute.
	 * @param name The attribute's name.
	 */
	public void removeAttribute(String name) {
		attributes.remove(name);
	}

	/**
	 * Removes every attribute. Called when the character leaves the world.
	 */
	void clearAttributes() {
		attributes.clear();
	}

	/**
	 * Deals damage to this character: lowers its hitpoints (never below zero)
	 * and shows a hit splat and health bar to every client that can see it.
	 * Clients show at most two hits per character per pulse; further hits in
	 * the same pulse still deal damage but are not shown.
	 * @param damage The damage to deal.
	 * @param type The hit type: see {@link HitBlock}.
	 * @return The damage actually dealt, which is limited to the remaining
	 * hitpoints.
	 */
	public int damage(int damage, int type) {
		Skill hitpoints = skillSet.getSkill(Skill.HITPOINTS);
		int dealt = Math.clamp(damage, 0, hitpoints.getCurrentLevel());
		int remaining = hitpoints.getCurrentLevel() - dealt;
		int maximum = hitpoints.getMaximumLevel();
		skillSet.setSkill(Skill.HITPOINTS, new Skill(hitpoints.getExperience(), remaining, maximum));

		if (!blockSet.contains(HitUpdateBlock.class)) {
			blockSet.add(SynchronizationBlock.createHitUpdateBlock(dealt, type, remaining, maximum));
		} else if (!blockSet.contains(SecondaryHitUpdateBlock.class)) {
			blockSet.add(SynchronizationBlock.createSecondaryHitUpdateBlock(dealt, type, remaining, maximum));
		}
		return dealt;
	}

	/**
	 * Deals damage to this character, showing a blocked (blue) splat for zero
	 * damage and a normal (red) one otherwise.
	 * @param damage The damage to deal.
	 * @return The damage actually dealt.
	 */
	public int damage(int damage) {
		return damage(damage, damage > 0 ? HitBlock.TYPE_NORMAL : HitBlock.TYPE_BLOCKED);
	}

	/**
	 * Checks if this character has no hitpoints left.
	 * @return {@code true} if so, {@code false} if not.
	 */
	public boolean isDead() {
		return skillSet.getSkill(Skill.HITPOINTS).getCurrentLevel() == 0;
	}

	/**
	 * Makes clients keep this character turned towards another character
	 * until {@link #resetInteraction()} is called.
	 * @param other The character to face.
	 */
	public void interactWith(Character other) {
		int index = other instanceof Player ? other.getIndex() + InteractingCharacterBlock.PLAYER_INDEX_OFFSET : other.getIndex();
		blockSet.add(SynchronizationBlock.createInteractingCharacterBlock(index));
	}

	/**
	 * Stops clients turning this character towards another character.
	 */
	public void resetInteraction() {
		blockSet.add(SynchronizationBlock.createInteractingCharacterBlock(InteractingCharacterBlock.RESET_INDEX));
	}

	/**
	 * Sends a message to the character.
	 * @param message The message.
	 */
	public void sendMessage(String message) {
		send(new ServerMessageEvent(message));
	}

}
