package org.apollo.game.model.def;

/**
 * Represents a type of {@link org.apollo.game.model.obj.StaticObject}: the
 * cache's object ("loc") definition, as far as the server needs it. The client
 * reads the same data for drawing; the server keeps what decides where
 * players can walk and what they can interact with.
 * @author Graham
 */
public final class StaticObjectDefinition {

	/**
	 * The definitions.
	 */
	private static StaticObjectDefinition[] definitions = new StaticObjectDefinition[0];

	/**
	 * Initialises the class with the specified set of definitions.
	 * @param definitions The definitions.
	 * @throws IllegalArgumentException If a definition is not at the index of
	 * its id.
	 */
	public static void init(StaticObjectDefinition[] definitions) {
		for (int id = 0; id < definitions.length; id++) {
			if (definitions[id].getId() != id) {
				throw new IllegalArgumentException("Object definition id mismatch at " + id + ".");
			}
		}
		StaticObjectDefinition.definitions = definitions;
	}

	/**
	 * Gets the number of definitions.
	 * @return The number of definitions.
	 */
	public static int count() {
		return definitions.length;
	}

	/**
	 * Gets a definition, as the client does: an id past the last definition
	 * gets definition 0.
	 * @param id The id.
	 * @return The definition.
	 * @throws IndexOutOfBoundsException If the id is negative, or there are no
	 * definitions.
	 */
	public static StaticObjectDefinition forId(int id) {
		return definitions[id < definitions.length ? id : 0];
	}

	/**
	 * The id.
	 */
	private final int id;

	/**
	 * The name, or null.
	 */
	private String name;

	/**
	 * The description, or null.
	 */
	private String description;

	/**
	 * The width, along x, in tiles, before rotation.
	 */
	private int width = 1;

	/**
	 * The length, along y, in tiles, before rotation.
	 */
	private int length = 1;

	/**
	 * Whether it blocks walking.
	 */
	private boolean solid = true;

	/**
	 * Whether it blocks projectiles (and so the line of sight of ranged and
	 * magic attacks).
	 */
	private boolean impenetrable = true;

	/**
	 * Whether it can be interacted with.
	 */
	private boolean interactive;

	/**
	 * Whether it is only decoration (never solid).
	 */
	private boolean decorative;

	/**
	 * The sides it cannot be interacted with from, as a bit set (1 north, 2
	 * east, 4 south, 8 west, before rotation).
	 */
	private int interactionSides;

	/**
	 * The right-click options, null where there is none.
	 */
	private final String[] options = new String[5];

	/**
	 * Creates the definition, with the client's defaults.
	 * @param id The id.
	 */
	public StaticObjectDefinition(int id) {
		this.id = id;
	}

	/**
	 * Gets the id.
	 * @return The id.
	 */
	public int getId() {
		return id;
	}

	/**
	 * Gets the name, or null.
	 * @return The name.
	 */
	public String getName() {
		return name;
	}

	/**
	 * Sets the name, or null.
	 * @param name The name.
	 */
	public void setName(String name) {
		this.name = name;
	}

	/**
	 * Gets the description, or null.
	 * @return The description.
	 */
	public String getDescription() {
		return description;
	}

	/**
	 * Sets the description, or null.
	 * @param description The description.
	 */
	public void setDescription(String description) {
		this.description = description;
	}

	/**
	 * Gets the width, along x, in tiles, before rotation.
	 * @return The width.
	 */
	public int getWidth() {
		return width;
	}

	/**
	 * Sets the width, along x, in tiles, before rotation.
	 * @param width The width.
	 */
	public void setWidth(int width) {
		this.width = width;
	}

	/**
	 * Gets the length, along y, in tiles, before rotation.
	 * @return The length.
	 */
	public int getLength() {
		return length;
	}

	/**
	 * Sets the length, along y, in tiles, before rotation.
	 * @param length The length.
	 */
	public void setLength(int length) {
		this.length = length;
	}

	/**
	 * Gets whether it blocks walking.
	 * @return {@code true} if so.
	 */
	public boolean isSolid() {
		return solid;
	}

	/**
	 * Sets whether it blocks walking.
	 * @param solid {@code true} if so.
	 */
	public void setSolid(boolean solid) {
		this.solid = solid;
	}

	/**
	 * Gets whether it blocks projectiles.
	 * @return {@code true} if so.
	 */
	public boolean isImpenetrable() {
		return impenetrable;
	}

	/**
	 * Sets whether it blocks projectiles.
	 * @param impenetrable {@code true} if so.
	 */
	public void setImpenetrable(boolean impenetrable) {
		this.impenetrable = impenetrable;
	}

	/**
	 * Gets whether it can be interacted with.
	 * @return {@code true} if so.
	 */
	public boolean isInteractive() {
		return interactive;
	}

	/**
	 * Sets whether it can be interacted with.
	 * @param interactive {@code true} if so.
	 */
	public void setInteractive(boolean interactive) {
		this.interactive = interactive;
	}

	/**
	 * Gets whether it is only decoration.
	 * @return {@code true} if so.
	 */
	public boolean isDecorative() {
		return decorative;
	}

	/**
	 * Sets whether it is only decoration.
	 * @param decorative {@code true} if so.
	 */
	public void setDecorative(boolean decorative) {
		this.decorative = decorative;
	}

	/**
	 * Gets the sides it cannot be interacted from, as a bit set.
	 * @return The sides it cannot be interacted from.
	 */
	public int getInteractionSides() {
		return interactionSides;
	}

	/**
	 * Sets the sides it cannot be interacted from, as a bit set.
	 * @param interactionSides The sides it cannot be interacted from.
	 */
	public void setInteractionSides(int interactionSides) {
		this.interactionSides = interactionSides;
	}

	/**
	 * Gets a right-click option.
	 * @param index The option's index, 0 to 4.
	 * @return The option, or null if there is none.
	 */
	public String getOption(int index) {
		return options[index];
	}

	/**
	 * Sets a right-click option.
	 * @param index The option's index, 0 to 4.
	 * @param option The option, or null for none.
	 */
	public void setOption(int index, String option) {
		options[index] = option;
	}

	/**
	 * Gets whether it has any right-click option.
	 * @return {@code true} if it does.
	 */
	public boolean hasOptions() {
		for (String option : options) {
			if (option != null) {
				return true;
			}
		}
		return false;
	}

	@Override
	public String toString() {
		return StaticObjectDefinition.class.getSimpleName() + " [id=" + id + ", name=" + name + ", size=" + width + "x"
				+ length + ", solid=" + solid + ", impenetrable=" + impenetrable + ", interactive=" + interactive + "]";
	}

}
