# Apollo (modified)

A game server for a classic version of RuneScape. Run it on your own computer, connect with a matching game client, and you have a small RuneScape world of your own to play in, test in or build on.

It is a modified version of [Apollo](https://github.com/apollo-rsps/apollo), an open-source server written to be easy to extend. The focus so far has been player-versus-player combat that feels like the original game.

**Current version: 1.0.6S** ([what the number means](#version-numbers)) · [Full list of changes](CHANGELOG.md)

> **This is a testing build, not a public server.** Any player can use commands that hand out items and levels, and the key that protects logging in is the same for everyone who downloads this project. Play with people you trust, and don't reuse a real password.

## Progress

Finished:

```
Player combat         [████████████████████] 100%
Group fights          [████████████████████] 100%
Magic                 [████████████████████] 100%
Prayer                [████████████████████] 100%
Skulls and death      [████████████████████] 100%
Items on the ground   [████████████████████] 100%
Map, walls and paths  [████████████████████] 100%
Running               [████████████████████] 100%
Accounts and saving   [████████████████████] 100%
```

Under way:

```
Poison                [██████████████████░░]  90%   you can't poison your own weapons yet
Mining                [██████████░░░░░░░░░░]  50%   you can mine, but rocks never run out
Doors and scenery     [█████░░░░░░░░░░░░░░░]  25%   banks, deposit boxes and altars work; doors don't open
```

Not started:

```
Monsters, townsfolk   [░░░░░░░░░░░░░░░░░░░░]   0%
Trading               [░░░░░░░░░░░░░░░░░░░░]   0%
Quests                [░░░░░░░░░░░░░░░░░░░░]   0%
Other trade skills    [░░░░░░░░░░░░░░░░░░░░]   0%
```

"Finished" means the planned feature is complete. The percentages for the rest are estimates.

## What you can do in the game

- **Fight other players** with melee weapons, bows, crossbows, thrown weapons and magic. Weapons have their real speeds, animations, bonuses and attack styles.
- **Use special attacks**, such as the dragon dagger's double stab or the granite maul's instant smash.
- **Cast every spell** in the modern and Ancient spellbooks. Fight with them (a staff can cast one for you automatically), teleport around the world, turn items into gold, enchant jewellery, smelt ore, charge orbs, or grab an item from across the room.
- **Fight in groups.** Parts of the Wilderness let any number of players fight at once, marked by crossed swords on your screen. There, one Ice Barrage can freeze a whole crowd.
- **Poison people.** Poisoned weapons, arrows and smoke spells do lasting damage. An antipoison potion cures it.
- **Pray.** All 18 prayers work. You can bury bones for experience and recharge at altars.
- **Risk your items.** When you die you keep your three most valuable items and drop the rest. Attack someone who hasn't attacked you and you get a skull, which means you keep none. The Protect Item prayer saves one more.
- **Drop and pick up items.** Only you can see what you drop for the first minute. After that, anyone can take it.
- **Use the terrain.** Walls block you, fences stop you but not arrows, and a chasing player can get stuck behind a tree, just as in the original.
- **Call Edgeville home.** New players start beside its bank, you come back there when you die, and `::home` teleports you there from almost anywhere.
- **Run, bank and mine**, and pick up where you left off next time you log in.

Outside those parts of the Wilderness, fights are one against one.

## Getting started

### What you need

- **Java 25** (a JDK, the version for developers).
- **A game client** that speaks the 317 protocol and uses the 377 game files. It isn't included.
- **The game files** (the "cache") for version 377: `main_file_cache.dat` and `main_file_cache.idx0` to `idx4`. They aren't included either.

### Start the server

1. Download this project.
2. Put the game files in the folder `data/fs/377/`.
3. Open a terminal in the project folder and build the server:

   ```
   ./mvnw package
   ```

4. Start it:

   ```
   ./run.sh
   ```

   These commands are for macOS and Linux. On Windows, build with `mvnw.cmd package`, and use a Bash shell such as Git Bash for `run.sh`.

5. Point your client at your computer and log in. A name that hasn't been used before becomes a new account, with the password you typed.

   Passwords are scrambled before they are saved, so nobody can read them, not even you. That also means a forgotten one can't be looked up. An account from before 1.0.6 is converted the next time its player logs in.

Settings are in `data/server.properties`, with a note on each. If logging in fails, check that the login key (`rsa`) there matches your client's. The web port, 80, may need administrator rights; the client can manage without it.

### Commands to try

Type these in the chat box:

| Command | What it does |
|---|---|
| `::home` | Teleports you to Edgeville. It won't work while you're Tele Blocked, above level 20 in the Wilderness, or for 10 seconds after a fight |
| `::changepassword old new` | Changes your password from `old` to `new`, which needs 5 to 20 characters and no spaces |
| `::max` | Raises all your skills to the maximum |
| `::item 4151` | Gives you an item by its number (4151 is an abyssal whip) |
| `::item 995 1000` | Gives you an amount of an item (1,000 coins) |
| `::bank` | Opens your bank |
| `::combat` | Shows the numbers behind your attacks |

Players can fight anywhere, not only in the Wilderness, so that combat is easy to test. **Dying costs you items anywhere, too.** To limit fighting to the Wilderness, set `@pvp_everywhere = false` in `data/plugins/combat/config.rb` and restart.

## Version numbers

Versions look like `1.0.6S`: **Version.Phase.Step**, then a letter for how far along the step is.

| Part | In `1.0.6S` | Meaning |
|---|---|---|
| Version | 1 | The major version of the project |
| Phase | 0 | The stage of that version |
| Step | 6 | The set of features being worked on |
| Letter | S | **S** started, **U** unfinished, **F** finished |

## For developers

The engine is written in Java and the game content in Ruby plugins, in `data/plugins/`. The larger plugins have their own guides:

- [Combat](data/plugins/combat/README.md): fighting, poison, skulls, death, and how to add weapons and special attacks
- [Magic](data/plugins/magic/README.md): spells, teleports, runes and spellbooks
- [Areas](data/plugins/areas/README.md): the Wilderness, group fighting, and how to add an arena or a minigame's grounds
- [Prayer](data/plugins/prayer/README.md): prayers, bones and altars

The server is designed for 2,000 players online at once. Networking uses Netty 4.2.22.

### Tests

`./mvnw test` runs them all. They cover the engine, combat tick by tick, saving, the network packets, and the whole server with simulated clients. Tests that need the 377 cache are skipped if it isn't in `data/fs/377`.

### What the server reads from the cache

| Cache data | Server | For |
|---|---|---|
| Items (`obj`) | Read at start-up | Names, values, stacking, notes, options |
| Objects (`loc`) | Read at start-up | Sizes, options, what blocks |
| Map (terrain and objects) | Read at start-up | Collision, line of sight, paths, checking clicks |
| NPCs (`npc`) | **Not yet** | Sizes, combat levels, options. Their stats, drops and spawns are not in the cache |
| Varbits and varps | **Not yet** | Quests, and the objects and NPCs that change with them |
| Animations (`seq`) | **Not yet** | Timing actions by their animations |
| Interfaces | Tests and tools only | Checking clicks against the open interface |
| Word filter (`wordenc`) | **Not yet** | Filtering chat on the server |
| Models, music, sounds, textures, floors, graphics | Sent to clients only | — |

Weights, equipment requirements, bonuses and which items cannot be traded are not in the cache; they come from `data/`. The package documentation of `org.apollo.fs.parser` says more.

## Credits and licence

Built on [Apollo](https://github.com/apollo-rsps/apollo); see [LICENSE](LICENSE). Item bonuses and other game data come from 2006Scape, and item weights from [osrsbox-db](https://github.com/osrsbox/osrsbox-db), both GPL-3.0; the data files say which. RuneScape belongs to Jagex, and this project is not connected with them.
