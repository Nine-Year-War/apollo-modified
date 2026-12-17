package org.apollo.game.sync.block;

/**
 * The interacting character {@link SynchronizationBlock}: makes clients keep
 * the character turned towards another character (e.g. its combat target)
 * until it is reset.
 */
public final class InteractingCharacterBlock extends SynchronizationBlock {

	/**
	 * The value which tells clients the character is no longer interacting.
	 */
	public static final int RESET_INDEX = 65535;

	/**
	 * The offset added to a player's index, which distinguishes players from
	 * NPCs (whose indices are sent as-is).
	 */
	public static final int PLAYER_INDEX_OFFSET = 32768;

	/**
	 * The interaction index, as the client expects it.
	 */
	private final int interactionIndex;

	/**
	 * Creates the interacting character block.
	 * @param interactionIndex The interaction index, as the client expects it:
	 * see {@link #RESET_INDEX} and {@link #PLAYER_INDEX_OFFSET}.
	 */
	public InteractingCharacterBlock(int interactionIndex) {
		this.interactionIndex = interactionIndex;
	}

	/**
	 * Gets the interaction index.
	 * @return The interaction index.
	 */
	public int getInteractionIndex() {
		return interactionIndex;
	}

}
