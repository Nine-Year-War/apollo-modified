/**
 * Contains classes which parse files within the game's cache.
 * <p>
 * What the server reads, as it starts:
 * <ul>
 *   <li><strong>Items</strong> ({@code obj} in the config archive): names,
 *   descriptions, values, options, and which are stackable, members' or
 *   notes. The lighting, models, team capes and stack models are read past:
 *   only clients draw them.</li>
 *   <li><strong>Objects</strong> ({@code loc}): names, sizes, options, what
 *   they block, and the sides they are used from. The varbits and varps that
 *   change an object into another (quest scenery, farming patches) are read
 *   past, until something sets them.</li>
 *   <li><strong>The map</strong> (cache 4, listed by {@code map_index} in the
 *   version list): each square's blocked tiles, bridges and objects. The
 *   ground's heights and colours are read past.</li>
 * </ul>
 * What the cache has that nothing reads yet, and what will need it:
 * <ul>
 *   <li>{@code npc}: names, sizes, combat levels, options, animations and the
 *   varbits that change them. NPCs need it before anything else. It does not
 *   have their hitpoints, stats, drops or spawns: the original servers kept
 *   those, so they need files of our own.</li>
 *   <li>{@code varbit} and {@code varp}: which bits of which setting a varbit
 *   is. Quests, and the objects and NPCs that change with them.</li>
 *   <li>{@code seq}: the length and priority of animations, for actions that
 *   last as long as theirs. The plugins' animations were timed by hand.</li>
 *   <li>The interface archive: which buttons an interface has. The {@link
 *   org.apollo.tools.InterfaceDumper} and the tests read it; the server
 *   could check clicks against the interfaces that are open.</li>
 *   <li>The word filter archive ({@code wordenc}): for filtering chat on the
 *   server. Clients filter what they show already.</li>
 * </ul>
 * Models, animations, music, textures, sounds, floors, graphics and player
 * models are only for clients, which the update server sends them to.
 * <p>
 * The cache does not say what an item weighs, what wearing it does or needs
 * ({@code data/equipment-377.dat}, {@code data/item-weights.txt} and the
 * combat plugin's bonus table do), or whether it can be traded
 * ({@code data/untradeable-items.txt} does).
 */
package org.apollo.fs.parser;
