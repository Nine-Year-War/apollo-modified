# Apollo (modified)

Apollo is a high-performance, modular RuneScape emulator with a collection of utilities for managing data files and plugins.

This repository is a modified version of Apollo. Its main addition is a **prototype melee combat system** for fights between players. It also includes the engine changes that combat needed and an upgrade to Netty 4.2.22. This README describes what has changed, what the combat prototype can and cannot do yet, and how far it is from a complete combat system.

## What has changed from Apollo

### Combat prototype (`data/plugins/combat/`)

Players can now fight each other with melee:

- **Attack option:** every player gets an "Attack" right-click option on other players when they log in.
- **Chasing:** the attacker walks after the target until they are next to it, and gives up if the target gets more than 15 tiles away.
- **Accuracy and damage:** each attack compares an attack roll against a defence roll, using the well-known RuneScape melee formulas. A hit that lands deals between 0 and the max hit.
- **Weapons:** attack speed, animation and bonuses depend on the weapon. For example, a scimitar attacks every 4 ticks and a 2h sword every 7. Fighting unarmed is supported.
- **Armour:** a defence bonus is calculated from the armour worn in the head, body, shield, legs, hands and feet slots.
- **Attack styles:** accurate, aggressive, defensive and controlled. Each style gives its usual hidden level boost and trains its usual skills.
- **Experience:** 4 XP per damage in the skills the style trains, plus 1.33 Hitpoints XP per damage.
- **Hit splats and health bars:** these show to everyone nearby, including blue splats for zero-damage hits. Attackers turn to face their target, and targets play a block animation.
- **Auto retaliate:** a player who is standing still fights back when attacked.
- **Wilderness rules:** when the rules are switched on, fights only happen in the Wilderness, using the usual combat-level range for each Wilderness level.
- **Single-way combat:** while two players are fighting, nobody else can attack either of them. This lasts for 8 ticks after the last hit.
- **Logout lock:** a player can't use the logout button for about 10 seconds after their last hit, given or taken.
- **Death and respawn:** a defeated player plays the death animation, then reappears in Lumbridge with their stats restored. A player who logs out while dying is respawned when they next log in.

The plugin is split into files by responsibility:

| File | What it holds |
| --- | --- |
| `config.rb` | Rules and timings: Wilderness bounds, respawn point, tick lengths, chase distance. Change these freely. |
| `formulas.rb` | Pure accuracy and max-hit formulas, with no game state. |
| `equipment.rb` | Weapon and armour bonuses. |
| `death.rb` | Per-player combat state, the death sequence and respawn. |
| `combat.rb` | The fight loop: starting, chasing, attacking, retaliating. |
| `commands.rb` | Player and admin commands. |

#### Commands

| Command | Who can use it | What it does |
| --- | --- | --- |
| `::style [accurate\|aggressive\|defensive\|controlled]` | Everyone | Shows or sets your attack style. |
| `::retaliate` | Everyone | Turns auto retaliate on or off. |
| `::combat` | Everyone | Shows your weapon's speed and bonuses, your max hit and your armour's defence bonus. |
| `::pvp` | Admins | Switches between combat everywhere and combat only in the Wilderness. |
| `::heal` | Admins | Restores your stats. |

### Engine changes made for combat

These changes are in the Java code and can be reused by future content:

- **Damage and hit splats:** `Character.damage(...)` lowers hitpoints and sends the hit splat and health bar. It also sends the second splat when there are two hits in one tick.
- **Facing:** `Character.interactWith(...)` and `resetInteraction()` keep one character turned towards another.
- **Plugin state:** characters can hold attributes (`getAttribute` / `setAttribute`), which plugins use to keep state such as combat timers. These attributes are not saved.
- **Game tick:** `World.getTick()` counts game ticks of 600 ms, so content can time things in ticks.
- **Login hook:** a `LoginListener` hook lets plugins react to logins with `on :login`. Plugins can also handle right-click options on players with `on :player_option`.
- **New 317 packets:** the five player right-click options (opcodes 128, 153, 73, 139 and 39) are decoded, and `SetPlayerActionEvent` sets the text of an option.
- **Scheduler:** tasks can now be scheduled safely from other threads, and a task that throws an exception is stopped and logged. Before, one failing task stopped the rest of that tick.
- **Bug fixes:**
  - Walking steps now keep the player's height level.
  - The initial login packets are now sent after the player has been registered.

### Other changes

- **Netty 4.2.22:** the networking library has been upgraded.
- **Admin-only commands opened up:** `::bank`, `::item` and `::max` can now be used by every player. This makes combat easier to test (see the limitations below).
- **Save files not tracked:** player save files (`data/savedGames/`) are no longer tracked by git.

## Building and running

You need **JDK 25 or newer** and **Maven 3.9 or newer**.

1. Build the server and run the tests with `mvn package`. This creates `target/apollo.jar`, with its dependencies in `target/lib/`.
2. Copy the game cache into `data/fs/<revision>/`. The cache revision and client protocol are set in `data/server.properties` (by default `cache=377` and `release=317`).
3. Start the server:

   ```sh
   java --enable-native-access=ALL-UNNAMED -jar target/apollo.jar
   ```

To try combat, log in with two clients, right-click one player from the other and choose **Attack**. Combat is allowed everywhere by default, so you don't need to go to the Wilderness first. You can use `::item` to spawn a weapon and `::max` to max out your stats.

Run the tests on their own with `mvn test`. The combat formulas, weapon and armour bonuses and Wilderness levels are covered in `test/org/apollo/plugins/TestCombatPlugin.java`.

## Limitations of the combat prototype

This is a prototype. It is good enough to test fights between two players, but not ready for a live server.

**Not ready for a public server**

- Every player can use `::item`, `::bank` and `::max`, so anyone can spawn items and max out their stats. Before going public, change these back to `RIGHTS_ADMIN` in `data/plugins/cmd-*`.
- Combat is allowed everywhere by default (`@pvp_everywhere = true` in `config.rb`). Set it to `false`, or use `::pvp`, to only allow fights in the Wilderness.
- The logout lock only blocks the logout button. A player who closes their client or loses connection still leaves mid-fight.

**Only player-vs-player melee**

- There are no NPCs in the engine yet, so NPCs can't be fought. This is the largest missing piece.
- There is no ranged, magic, prayer, special attacks, poison, food or potions.
- The combat packets are only registered for the 317 protocol (`release=317`). With `release=377`, the Attack option does not work.

**Approximate equipment stats**

- Apollo has no item bonus data, so bonuses are estimated from item names. The metal in the name sets the tier (Bronze through Dragon), and the weapon or armour type scales it. The Abyssal whip is the only special case.
- Items whose names don't match a known pattern give no bonus.
- There is no difference between stab, slash and crush. Armour gives one overall defence bonus, and only weapons add strength, so amulets and other gear don't.
- Most weapons use the same slash animation.

**Movement**

- There is no collision data, so chasing moves in a straight line, even through walls and obstacles.
- Melee only reaches the four tiles next to the target, not the diagonals.
- A fight stops if the players end up on different height levels.

**Rules and death**

- Death has no penalty: no items are dropped or lost, nobody gets a skull or loot, and everyone respawns in Lumbridge.
- The Wilderness is a single rectangle (x 2944–3391, y 3520–3967). There are no multi-combat zones and no safe spots inside it.
- A player only fights back if they are standing still. A player who is walking or doing something else does not retaliate.

**Interface and state**

- Attack style and auto retaliate are set with commands (`::style`, `::retaliate`), not with the combat tab.
- Combat state is not saved. Attack style and auto retaliate go back to their defaults (accurate, on) when a player logs in again.
- Clients can show at most two hit splats per character per tick. A third hit in the same tick still deals damage but is not shown.

## Progress towards a complete combat system

**Overall: about 34% complete**

```
[███████░░░░░░░░░░░░░] 33.5%
```

The figure is a weighted estimate. Each milestone below has a weight based on how much work it is likely to be, and partly finished milestones count for part of their weight. Adding these up gives 33.5 out of 100. Update the table as work lands.

| # | Milestone | Weight | Status | Done | Counts for |
| --- | --- | ---: | --- | ---: | ---: |
| 1 | **Engine foundations:** hit splats, facing, game tick, character attributes, login hook, player option packets | 10 | ✅ Done (317 protocol) | 100% | 10 |
| 2 | **Player-vs-player melee:** attack, chase, accuracy and damage, weapon speeds, animations, XP, retaliation | 15 | ✅ Done | 100% | 15 |
| 3 | **PvP rules:** Wilderness levels, single-way combat, logout lock | 5 | 🟡 Mostly done: no multi-combat zones, logout lock can be bypassed by disconnecting | 80% | 4 |
| 4 | **Death and respawn** | 5 | 🟡 Partly done: respawn works, but nothing is dropped or lost and there are no skulls | 50% | 2.5 |
| 5 | **Real equipment data:** item bonus tables, stab/slash/crush, every bonus type | 10 | 🟡 Started: bonuses estimated from item names | 10% | 1 |
| 6 | **Combat interface:** weapon tab, style buttons, auto retaliate button | 5 | 🟡 Started: commands only | 20% | 1 |
| 7 | **Pathfinding and collision** | 5 | ⬜ Not started | 0% | 0 |
| 8 | **NPCs and NPC combat:** spawning, movement, aggression, drops | 20 | ⬜ Not started: the engine has no NPCs | 0% | 0 |
| 9 | **Ranged:** bows, ammunition, projectiles, ammo use | 8 | ⬜ Not started | 0% | 0 |
| 10 | **Magic:** combat spells, runes, projectiles, autocast | 10 | ⬜ Not started | 0% | 0 |
| 11 | **Prayer:** protection and stat-boost prayers, prayer drain | 4 | ⬜ Not started | 0% | 0 |
| 12 | **Consumables and effects:** food, potions, poison, special attacks | 3 | ⬜ Not started | 0% | 0 |
| | **Total** | **100** | | | **33.5** |

### Suggested next steps

1. **Make it safe to host:** put the admin-only commands back, disable combat outside the Wilderness by default and stop disconnecting from ending a fight (milestone 3). This is a small amount of work.
2. **Death penalties:** add item drops on death, skulls and protect-item rules (milestone 4).
3. **Item bonus tables:** replace the name-based estimates in `equipment.rb`. Only `weapon_profile` and `armour_defence` need to change (milestone 5).
4. **NPC support:** add NPCs to the engine. This is the largest milestone, and later work depends on it, because fighting NPCs needs NPCs to exist first (milestone 8).

## Developer information

This fork is based on [Apollo](https://github.com/apollo-rsps/apollo). Most discussion about upstream Apollo happens on the Apollo [Discord](https://discord.gg/Fuft67P). For problems specific to this fork, create a GitHub issue in this repository. If you make a pull request, please make sure all tests still pass after your changes, and that your code style matches the rest of Apollo.
