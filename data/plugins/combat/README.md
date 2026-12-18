# Combat plugin

Player-versus-player melee combat, written as Ruby content on top of a small
set of engine hooks. Version: apollo-mod 1.0.3F.

## Words used

The plugin uses RuneScape's own terms, which are easy to mix up:

| Term | Meaning | Examples | Where |
|---|---|---|---|
| Combat style | How a character fights | melee (ranged, magic in 1.0.5) | `melee.rb` |
| Attack style | The option chosen on the combat tab | accurate, aggressive, defensive, controlled | `styles.rb` |
| Attack type | What a hit is checked against | `:stab`, `:slash`, `:crush`, `:magic`, `:ranged` | `equipment.rb` |
| Boost | Invisible levels an attack style adds | accurate: +3 Attack | `styles.rb` |
| Bonus | A number on an item's equipment stats | Rune scimitar: +45 slash | `equipment.rb` |

## Files

Scripts load in this order (see `plugin.xml`); each only uses the ones above it.

| File | Contents |
|---|---|
| `config.rb` | Tunable numbers and ids: areas, timings, experience rates, the PvP switch |
| `state.rb` | Per-character fight state, kept in character attributes (never saved) |
| `styles.rb` | Attack styles: boosts and the skills each trains |
| `formulas.rb` | Accuracy and max hit maths. Pure Ruby, unit tested |
| `equipment.rb` | Item bonuses and weapon profiles, from a swappable source |
| `rules.rb` | Who may attack whom: Wilderness, single-way combat, logout lock |
| `melee.rb` | The melee combat style: reach, approach and the damage roll |
| `death.rb` | The death animation and respawn |
| `combat.rb` | The per-tick `CombatAction`, hit resolution, and the hooks into the game |
| `commands.rb` | `::style`, `::retaliate`, `::combat`, and admin `::pvp` and `::heal` |

## How a fight runs

Every tick (600 ms) the engine handles incoming packets, then runs scheduled
tasks, then sends every client its updates:

1. Choosing **Attack** on a player sends a `PlayerActionEvent`; the
   `on :player_option` hook calls `Combat.start`, which checks `Rules` and
   starts a `CombatAction`.
2. Each tick the `CombatAction` checks the fight can go on, then asks the
   combat style (`Melee`) whether the target is in reach. If not, it
   approaches; if so, it attacks when the weapon's timer allows.
3. `Combat.attack` rolls the damage with the combat style and plays the attack
   animation. `Combat.resolve_hit` then applies the damage (hit splat and
   health bar), the victim's block animation and the experience, and either
   kills the victim or makes it retaliate.

Everything an attack changes is sent to clients in the same tick.

## Adding and removing content

**A weapon or armour piece.** For now, bonuses are estimated from item names
(`Equipment::NameEstimates`): add a name pattern to `WEAPON_TYPES` or
`ARMOUR_TYPES`, or an exact name to `SPECIAL_WEAPONS`.

**Real bonus data (1.0.4).** Write an object with `bonuses(item_id, name, slot)`
returning a `Combat::Bonuses` and `weapon(item_id, name)` returning a
`Combat::WeaponProfile` (or nil), then set `Combat::Equipment.source` to it.
Nothing else changes: every caller goes through `Equipment.bonuses_for` and
`Equipment.weapon_for`.

**An attack style.** Add an `AttackStyle` to `Styles::ALL`. The combat-tab
buttons (1.0.4) should call `Styles.choose`.

**A combat style (ranged and magic, 1.0.5).** Write a module answering
`in_reach?(from, to)`, `approach(attacker, target_position)` and
`roll(attacker, victim, weapon, style)`, as `Melee` does, and return it from
`Combat.combat_style_for`. Hits it deals go through `Combat.resolve_hit`, so
experience, retaliation and death come for free. Projectile delays belong in
the combat style, which can schedule `resolve_hit` for a later tick.

**A special attack (1.0.4).** Specials are a different `roll` (and animation
or graphic) for one attack. Hang them off the weapon profile and branch in
`Combat.attack` before the roll; leave `resolve_hit` unchanged.

**A rule.** Add a check to `Rules.refusal`, which returns the message to show
or nil. It runs when a fight starts and on every tick of it.

**Fight state.** Add a key to `State` (and to `State::FIGHT` if it should be
cleared on respawn). Read and write it with `State.get` and `State.set`.

**Removing the plugin.** Delete or move this folder. Nothing else depends on
it: the logout button checks `defined?(Combat)` before asking about the
combat lock.

## Public API

Other plugins may call:

- `Combat.start(attacker, victim)`: start a fight, if the rules allow it.
- `Combat.logout_locked?(player)`: whether the player fought too recently to
  log out (used by `logout/logout.rb`).
- `Combat.dying?(character)`, `Combat.restore_stats(character)`,
  `Combat.respawn(character)`.

Everything else is internal and may change between versions.

## Engine hooks it relies on

Java: `Character#damage`, `#dead?`, `#interact_with`, `#reset_interaction`,
`#get_attribute`/`#set_attribute`, `#action`; `World#tick`;
`SetPlayerActionEvent`. Ruby (`bootstrap.rb`): `on :login`,
`on :player_option`, `schedule`.

## Testing

`test/org/apollo/plugins/TestCombatPlugin.java` loads the game-independent
scripts (`config.rb` to `rules.rb`) into JRuby and checks the formulas, styles,
estimates and Wilderness levels. Run it with `./mvnw test`.

## Limits

- Bonuses are estimates from item names, not real item stats.
- There are no NPCs, ground items (so no drops on death) or collision (chasing
  walks in a straight line).
- The attack style is set with `::style`, not the combat-tab buttons.
- Combat update blocks are only encoded for 317-protocol clients.
- PvP is on everywhere by default (`Combat.pvp_everywhere`), for testing.
