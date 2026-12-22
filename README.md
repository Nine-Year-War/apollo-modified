# Apollo (modified)

A modified version of [Apollo](https://github.com/apollo-rsps/apollo), the modular RuneScape emulator. Current version: apollo-mod 1.0.5U.

## Changes

- **Melee combat between players:** an Attack option, chasing, accuracy and damage rolls, hit splats, XP, auto retaliate, Wilderness and single-way rules, a logout lock, and death and respawn.
- **Combat interfaces:** the combat tab follows the wielded weapon, with working attack style buttons, the special attack bar and the auto retaliate button. The equipment tab shows real bonuses.
- **Ranged combat between players:** bows, crossbows and thrown weapons with their ammo, range and line of sight, projectiles, and hits that land when the projectile does.
- **Magic combat between players:** every combat spell of the modern and Ancient spellbooks, cast from the spellbook or autocast with a staff, with runes, combination runes and elemental staffs as the client counts them, splashes, freezes, curses, Tele Block, Charge and the Ancient altar.
- **Ground items:** dropping and taking items, private to their owner for 60 seconds, public until they disappear after 3 minutes; arrows and thrown weapons landing under their target; world items that respawn. Built so no item can be duplicated or lost, and so each client is sent only what it can see.
- **Prayer:** all 18 prayers with their drain, boosts, protection, head icons, Smite, Redemption and Retribution; burying bones and praying at altars.
- **Special attacks:** dragon dagger, longsword, mace, scimitar, halberd, spear and battleaxe, abyssal whip, granite maul, Excalibur, magic shortbow and longbow, and Seercull.
- **The map from the cache:** terrain, every object and its collision are loaded as the client builds its scene. Walking is checked against it, melee does not reach through walls, and arrows do not fly through them.
- **Chasing as in the game:** clicking Attack walks the client's path; a target on the move is followed in straight steps, so obstacles can stop the chase until the player clicks again.
- **Running:** the run button, ctrl-click running and run energy, which weight drains and Agility restores. Weapons change how players stand, walk and run.
- **Real item data:** bonuses for 914 items and weights for 4,139, real weapon speeds and animations, and stats that recover over time.
- **Safe saving:** a player is copied in one moment on the game thread and written in one step, so a save is never half of anything, and a name cannot log in while its last save is on its way. Everyone is saved every 5 minutes and when the server stops. Closing the client is no way out of a fight.
- **Saved settings:** attack style, auto retaliate, special and run energy and the run button are kept between logins. Older saves still load.
- **PID:** players are processed in an order that is shuffled every 60 to 90 seconds, which decides who hits first on the same tick.
- **Engine support for combat:** damage and hit splats, facing, forced chat, interface, config, run energy and weight packets, a game tick counter, character attributes, login and logout hooks, the player right-click option, spell-on-player, item option and take packets, the client's zone packets for ground items, and holding a character still (freezes, stuns).
- **Clicks are checked:** objects must be where the client says they are, on the player's plane; worn items cannot be dragged into other slots; the bank only works while it is open; and amounts cannot be negative.
- **Fixes:** stacks at the limit of what an amount can hold (once destroyed or made negative), a bank deposit onto a full stack (once lost), burying bones from the client, plugins load after the plugins they depend on, item names (every rune among 172 items lost its name to a misread definition code), scheduled tasks run on time (a delay of n ran every n + 1 ticks), equipment no longer duplicates, the combat level is right, 154 weapons that could not be wielded now can be, the scheduler is safer, walking keeps the player's height level, the login packets are sent in the right order, and every packet is checked against the 317 and 377 clients (six decoders read a field wrongly and three packet lengths were wrong).
- **Netty 4.2.22.**

## What the server reads from the cache

| Cache data | Server | For |
|---|---|---|
| Items (`obj`) | Read at start-up | Names, values, stacking, notes, options |
| Objects (`loc`) | Read at start-up | Sizes, options, what blocks |
| Map (terrain and objects) | Read at start-up | Collision, line of sight, paths, checking clicks |
| NPCs (`npc`) | **Not yet** | NPCs: sizes, combat levels, options. Their stats, drops and spawns are not in the cache |
| Varbits and varps | **Not yet** | Quests, and the objects and NPCs that change with them |
| Animations (`seq`) | **Not yet** | Timing actions by their animations |
| Interfaces | Tests and tools only | Checking clicks against the open interface |
| Word filter (`wordenc`) | **Not yet** | Filtering chat on the server |
| Models, music, sounds, textures, floors, graphics | Sent to clients only | — |

The package documentation of `org.apollo.fs.parser` says more. Weights, equipment requirements and bonuses are not in the cache; they come from `data/`. Whether an item can be traded comes from nowhere yet, and drop on death will need it.

## Tests

`./mvnw test` runs them all. Tests that need the 377 cache are skipped if it is not in `data/fs/377`.

- **Whole server** (`TestServer`): real cache, plugins, sessions and saves, played one pulse at a time.
- **Saving** (`TestPlayerSaving`) and **the update server** (`TestUpdateServer`), through their real threads.
- **Clicks a real client would not send** (`TestEventHandlers`), and packets byte for byte as the client writes and reads them (`test/org/apollo/net`).
- **Combat, prayer and magic**, tick by tick (`test/org/apollo/plugins`), and every id they send against the client's cache.
- **The engine**: map, paths, ground items, inventories, bank, run energy, synchronization, scheduler.

## Combat system progress

```
[███████████████████░] 95%
```

Melee, ranged, magic and prayer are complete, on the map and collision loaded from the cache, and items lie on the ground (1.0.5U). Still to come for 1.0.5F: skulling, and drop on death.
