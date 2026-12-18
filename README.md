# Apollo (modified)

A modified version of [Apollo](https://github.com/apollo-rsps/apollo), the modular RuneScape emulator. Current version: apollo-mod 1.0.4S.

## Changes

- **Melee combat between players:** an Attack option, chasing, accuracy and damage rolls, hit splats, XP, auto retaliate, Wilderness and single-way rules, a logout lock, and death and respawn.
- **Combat interfaces:** the combat tab follows the wielded weapon, with working attack style buttons, the special attack bar and the auto retaliate button. The equipment tab shows real bonuses.
- **Special attacks:** dragon dagger, longsword, mace, scimitar, halberd, spear and battleaxe, abyssal whip, granite maul and Excalibur.
- **Real item bonuses** for 914 items, real weapon speeds and animations, and stats that recover over time.
- **Saved settings:** attack style, auto retaliate and special energy are kept between logins. Older saves still load.
- **Engine support for combat:** damage and hit splats, facing, forced chat, interface and config packets, a game tick counter, character attributes, a login hook and the player right-click option packets.
- **Fixes:** equipment no longer duplicates, the combat level is right, 154 weapons that could not be wielded now can be, the scheduler is safer, walking keeps the player's height level, and the login packets are sent in the right order.
- **Netty 4.2.22.**

## Combat system progress

```
[███████████░░░░░░░░░] 55%
```

Melee is in place (1.0.4). Next: ranged and magic (1.0.5).
