# Apollo (modified)

A modified version of [Apollo](https://github.com/apollo-rsps/apollo), the modular RuneScape emulator. Current version: apollo-mod 1.0.4U.

## Changes

- **Melee combat between players:** an Attack option, chasing, accuracy and damage rolls, hit splats, XP, auto retaliate, Wilderness and single-way rules, a logout lock, and death and respawn.
- **Combat interfaces:** the combat tab follows the wielded weapon, with working attack style buttons, the special attack bar and the auto retaliate button. The equipment tab shows real bonuses.
- **Special attacks:** dragon dagger, longsword, mace, scimitar, halberd, spear and battleaxe, abyssal whip, granite maul and Excalibur.
- **The map from the cache:** terrain, every object and its collision are loaded as the client builds its scene. Walking is checked against it, combat chases with the client's own pathfinding, and melee does not reach through walls.
- **Running:** the run button, ctrl-click running and run energy, which weight drains and Agility restores. Weapons change how players stand, walk and run.
- **Real item data:** bonuses for 914 items and weights for 4,139, real weapon speeds and animations, and stats that recover over time.
- **Saved settings:** attack style, auto retaliate, special and run energy and the run button are kept between logins. Older saves still load.
- **PID:** players are processed in an order that is shuffled every 60 to 90 seconds, which decides who hits first on the same tick.
- **Engine support for combat:** damage and hit splats, facing, forced chat, interface, config, run energy and weight packets, a game tick counter, character attributes, a login hook and the player right-click option packets.
- **Fixes:** scheduled tasks run on time (a delay of n ran every n + 1 ticks), equipment no longer duplicates, the combat level is right, 154 weapons that could not be wielded now can be, the scheduler is safer, walking keeps the player's height level, the login packets are sent in the right order, and every packet is checked against the 317 and 377 clients (six decoders read a field wrongly and three packet lengths were wrong).
- **Netty 4.2.22.**

## Combat system progress

```
[█████████████░░░░░░░] 65%
```

Melee is complete, and the map and collision that ranged and magic need are loaded from the cache (1.0.4U). Next: ranged and magic (1.0.5).
