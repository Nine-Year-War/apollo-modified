package org.apollo.game.sync.block;

/**
 * The forced chat {@link SynchronizationBlock}: text a character says without
 * typing it, such as a special attack's shout. Clients show it over the
 * character's head like ordinary chat.
 */
public final class ForceChatBlock extends SynchronizationBlock {

	/**
	 * The text.
	 */
	private final String text;

	/**
	 * Creates the forced chat block.
	 * @param text The text.
	 */
	ForceChatBlock(String text) {
		this.text = text;
	}

	/**
	 * Gets the text.
	 * @return The text.
	 */
	public String getText() {
		return text;
	}

}
