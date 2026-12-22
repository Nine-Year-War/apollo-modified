# Apollo (modified)

A modified version of [Apollo](https://github.com/apollo-rsps/apollo), the modular RuneScape emulator. Current version: apollo-mod 1.0.5U.

## Changes

- **Melee combat between players:** an Attack option, chasing, accuracy and damage rolls, hit splats, XP, auto retaliate, Wilderness and single-way rules, a logout lock, and death and respawn.
- **Combat interfaces:** the combat tab follows the wielded weapon, with working attack style buttons, the special attack bar and the auto retaliate button. The equipment tab shows real bonuses.
- **Ranged combat between players:** bows, crossbows and thrown weapons with their ammo, range and line of sight, projectiles, and hits that land when the projectile does.
- **Magic combat between players:** every combat spell of the modern and Ancient spellbooks, cast from the spellbook or autocast with a staff, with runes, combination runes and elemental staffs as the client counts them, splashes, freezes, curses, Tele Block, Charge and the Ancient altar.
- **Prayer:** all 18 prayers with their drain, boosts, protection, head icons, Smite, Redemption and Retribution; burying bones and praying at altars.
- **Special attacks:** dragon dagger, longsword, mace, scimitar, halberd, spear and battleaxe, abyssal whip, granite maul, Excalibur, magic shortbow and longbow, and Seercull.
- **The map from the cache:** terrain, every object and its collision are loaded as the client builds its scene. Walking is checked against it, melee does not reach through walls, and arrows do not fly through them.
- **Chasing as in the game:** clicking Attack walks the client's path; a target on the move is followed in straight steps, so obstacles can stop the chase until the player clicks again.
- **Running:** the run button, ctrl-click running and run energy, which weight drains and Agility restores. Weapons change how players stand, walk and run.
- **Real item data:** bonuses for 914 items and weights for 4,139, real weapon speeds and animations, and stats that recover over time.
- **Saved settings:** attack style, auto retaliate, special and run energy and the run button are kept between logins. Older saves still load.
- **PID:** players are processed in an order that is shuffled every 60 to 90 seconds, which decides who hits first on the same tick.
- **Engine support for combat:** damage and hit splats, facing, forced chat, interface, config, run energy and weight packets, a game tick counter, character attributes, a login hook, the player right-click option and spell-on-player packets, and holding a character still (freezes, stuns).
- **Fixes:** plugins load after the plugins they depend on, item names (every rune among 172 items lost its name to a misread definition code), scheduled tasks run on time (a delay of n ran every n + 1 ticks), equipment no longer duplicates, the combat level is right, 154 weapons that could not be wielded now can be, the scheduler is safer, walking keeps the player's height level, the login packets are sent in the right order, and every packet is checked against the 317 and 377 clients (six decoders read a field wrongly and three packet lengths were wrong).
- **Netty 4.2.22.**

## Combat system progress

```
[██████████████████░░] 90%
```

Melee, ranged, magic and prayer are complete, on the map and collision loaded from the cache (1.0.5U). Still to come for 1.0.5F: skulling, and ground items with drop on death.
