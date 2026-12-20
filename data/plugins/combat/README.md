# Combat plugin

Player-versus-player melee combat, written as Ruby content on top of a small
set of engine hooks: the combat tab and its attack styles, special attacks,
equipment bonuses, auto retaliate, recovery, death and respawn. Current as of
apollo-mod 1.0.4U.

## Words used

The plugin uses RuneScape's own terms, which are easy to mix up:

| Term | Meaning | Examples | Where |
|---|---|---|---|
| Combat style | How a character fights | melee (ranged, magic in 1.0.5) | `melee.rb` |
| Weapon class | A kind of weapon, with its own combat tab | scimitar, whip, 2h sword | `weapons.rb` |
| Stance | One button on a combat tab | Scimitar "Lunge" | `weapons.rb` |
| Attack style | The kind of a stance: its boosts and trained skills | accurate, aggressive, defensive, controlled | `styles.rb` |
| Attack type | What a hit is checked against | `:stab`, `:slash`, `:crush`, `:magic`, `:ranged` | `weapons.rb` |
| Boost | Invisible levels an attack style adds | accurate: +3 Attack | `styles.rb` |
| Bonus | A number on the equipment tab | Rune scimitar: +45 slash | `equipment.rb` |
| Special | A weapon's special attack, paid for with energy | Dragon dagger "Puncture" | `specials.rb` |

A scimitar's "Lunge (Controlled)" button is a stance whose attack type is
stab and whose attack style is controlled.

## Files

Scripts load in this order (see `plugin.xml`); each only uses the ones above it.

| File | Contents |
|---|---|
| `config.rb` | Tunable numbers and client ids: areas, timings, energy, experience rates, configs |
| `state.rb` | Per-character state in character attributes; registers what is saved |
| `styles.rb` | Attack styles: boosts and the skills each trains |
| `formulas.rb` | Accuracy and max hit maths. Pure Ruby, unit tested |
| `equipment.rb` | Item bonuses, read from `data/item-bonuses.txt`, and each character's total, cached until its equipment changes |
| `weapons.rb` | Weapon classes, their tabs and stances, which items belong to which, and their animations |
| `rules.rb` | Who may attack whom: Wilderness, single-way combat, logout lock |
| `specials.rb` | Special attack energy and every special attack |
| `melee.rb` | The melee combat style: reach, approach and the damage roll |
| `death.rb` | The death animation and respawn |
| `combat.rb` | The per-tick `CombatAction`, attacks, specials in a fight, stuns, hit resolution |
| `tabs.rb` | The combat tab, auto retaliate and equipment bonuses, and their buttons; weapon stand/walk/run animations |
| `recovery.rb` | Special energy coming back, Hitpoints healing, boosts wearing off, spread over the ticks by player index |
| `commands.rb` | `::style`, `::retaliate`, `::combat`, and admin `::pvp` and `::heal` |

## How a fight runs

Every tick (600 ms) the engine handles incoming packets, then runs scheduled
tasks, then sends every client its updates:

1. Choosing **Attack** on a player sends a `PlayerActionEvent`; the
   `on :player_option` hook calls `Combat.start`, which checks `Rules` and
   starts a `CombatAction`. Combat tab buttons arrive here too.
2. Each tick the `CombatAction` checks the fight can go on, then asks the
   combat style (`Melee`) whether the target is in reach (next to it, with
   no wall between). If so, it attacks when the weapon's timer allows. If
   not, it approaches along the path the client would walk to the target
   (`PathFinder`, searched again only when the target moves), and attacks on
   the same tick if that step brings it into reach: movement comes after tasks
   in a tick, so the reach is checked from where the step will land
   (`WalkingQueue#getNextPosition`), as RuneScape attacks on arrival. The
   weapon's timer only counts after an attack, never before the first.
3. `Combat.attack` takes the weapon's profile and the player's stance, and
   the special if one is switched on with enough energy. It plays the
   animation (and the special's graphics), then rolls each hit with the combat
   style. `Combat.resolve_hit` applies the damage (hit splat and health bar),
   the victim's block animation and the experience, and either kills the
   victim or makes it retaliate.

Everything an attack changes is sent to clients in the same tick.

Players act in PID order (`org.apollo.game.model.PidOrder`): their packets
are handled, and their `CombatAction`s run, lowest PID first, so on a tick
where two players attack each other the lower PID hits first. A target whose
PID comes first has already moved this tick, so the attacker sees where it
is going (`Combat.position_seen`). The order is shuffled every 100 to 150
ticks.

Attack animations are the cache's masked ones, which play on the upper body
while the legs walk; the client would hold a player still during a full-body
one, which shows on an attack made on arrival. See the top of `weapons.rb`.

## The combat interfaces

`tabs.rb` keeps the client's interfaces in step with the player:

- **On login** and **whenever the equipment changes** (an inventory listener
  on the equipment), it switches sidebar tab 0 to the weapon's tab, writes the
  weapon's name and model, sets config 43 to the stance, shows or hides the
  special bar, and writes the bonuses on the equipment tab (only the lines
  that changed since the last time). It also
  sets the stand, walk and run animations of the weapon (`Weapons.apply_movement`).
- **Style buttons** set config 43 in the client by themselves; the server
  records the index as the player's stance.
- **The special bar** reads configs 300 (energy, in tenths of a percent) and
  301 (switched on). Clicking it calls `Specials.clicked`.
- **Auto retaliate** is config 172 (0 on, 1 off), set by buttons 150 and 151
  on the player controls tab.

The ids come from the 377 cache. `org.apollo.tools.InterfaceDumper` lists
them (`java -cp target/apollo.jar:target/lib/* org.apollo.tools.InterfaceDumper 377 2423`),
and `TestCombatPlugin` checks every id the plugin uses against the cache.

## Adding and removing content

**An item's bonuses.** Edit its line in `data/item-bonuses.txt` (id, then
twelve numbers). Items not listed have none. To read bonuses from somewhere
else, set `Combat::Equipment.source` to any object with `bonuses(item_id)`
returning a `Combat::Bonuses`.

**A weapon.** If its name matches a rule in `Weapons::RULES` it already has a
class. Otherwise add a rule: a name pattern, the class, and any overrides
(`speed:`, `block_animation:`, `movement:` for the stand/walk/run
animations, and either `attack_animation:` for every stance or
`attack_animations:` with one per stance in button order, as the dragon
dagger has). Rules are checked in order, so put specific names first.

**A weapon class.** Add it to `Weapons::CLASSES` with its tab's ids (dump the
tab with `InterfaceDumper`) and its stances, in button order (config 43's
value is the index). The test checks the ids.

**A special attack.** Add a `Special` to `Specials::BY_ITEM`: its energy,
kind (`:attack`, `:instant`, `:shove` or `:self`), animation and graphics,
accuracy and damage multipliers, how many attack rolls it makes (the best
counts), its outcome (`:roll`, or `:all_or_nothing` for the maximum hit or
nothing, as the whip's), number of hits, and optionally a shout and an effect
(a Proc called with the attacker and the target). The weapon's tab must have
a special bar.

**An attack style.** Add an `AttackStyle` to `Styles::ALL` and name it in
the stances that use it.

**A combat style (ranged and magic, 1.0.5).** Write a module answering
`in_reach?(from, to)`, `approach(attacker, target_position)` and
`roll(attacker, victim, stance, special)`, as `Melee` does, and return it
from `Combat.combat_style_for` for weapon classes whose `combat_style` names
it. Hits it deals go through `Combat.resolve_hit`, so experience, retaliation
and death come for free. Projectile delays belong in the combat style, which
can schedule `resolve_hit` for a later tick.

**A rule.** Add a check to `Rules.refusal`, which returns the message to show
or nil. It runs when a fight starts and on every tick of it.

**State.** Add a key to `State` (and to `State::FIGHT` if it should be
cleared on respawn, or `State::SAVED` if it should be saved with the player).
Read and write it with `State.get` and `State.set`. Saved values must be
integers, booleans or strings.

**Removing the plugin.** Delete or move this folder. Nothing else depends on
it: the logout button checks `defined?(Combat)` before asking about the
combat lock. Players' saved combat settings stay in their save files,
unused.

## Public API

Other plugins may call:

- `Combat.start(attacker, victim)`: start a fight, if the rules allow it.
- `Combat.logout_locked?(player)`: whether the player fought too recently to
  log out (used by `logout/logout.rb`).
- `Combat.dying?(character)`, `Combat.stunned?(character)`,
  `Combat.stun(character, ticks)`, `Combat.restore_stats(character)`,
  `Combat.respawn(character)`.
- `Combat::Equipment.bonuses_for(character)`,
  `Combat::Weapons.profile_for(character)`,
  `Combat::Specials.energy(player)` and `set_energy(player, percent)`.

Run energy is not the plugin's: it belongs to the engine
(`Player#getRunEnergy`, see `org.apollo.game.model.RunEnergy`), which the
dragon scimitar's special and respawning use.

Everything else is internal and may change between versions.

## Engine hooks it relies on

Java: `Character#damage`, `#dead?`, `#interact_with`, `#reset_interaction`,
`#force_chat`, `#play_graphic`, `#get_attribute`/`#set_attribute`, `#action`;
`Player#run_energy`, `#movement_animations=`; `World#tick`,
`#collision_map` (`reached_object`, `traversable`), `#path_finder`
(`find_object`);
`SavedAttributes`; `InventoryAdapter`; the events
`SetPlayerActionEvent`, `SwitchTabInterfaceEvent`, `SetInterfaceTextEvent`,
`SetInterfaceItemModelEvent`, `SetInterfaceHiddenEvent` and `ConfigEvent`.
Ruby (`bootstrap.rb`): `on :login`, `on :player_option`, `on :event`,
`schedule`.

## Testing

`test/org/apollo/plugins/TestCombatPlugin.java` loads the scripts into JRuby
(`CombatScripts`) and checks the formulas
(including the best-of-two hit chance), styles, bonus table, weapon classes,
rules and animations, stance buttons, specials, their rolls and effects (with
players that are not logged in), the bonus cache, which bonus lines are sent,
how recovery is spread, and Wilderness levels. The game's hooks (`on`,
`schedule`) are replaced by ones that do nothing, so every script but
`commands.rb` loads. When `data/fs/377` is present it also checks every
interface, button and config id against the cache.

`TestCombatTiming` fights two players through the real `CombatAction`,
scheduler and walking queues, tick by tick: the first attack on the tick of
the click when adjacent, then a weapon's speed later; an attack on the tick
of arrival, walking or running; and a target with a lower PID seen where it
has stepped. Run the tests with `./mvnw test`.

## Limits

- No NPCs or ground items (so no drops on death). Doors stay as the cache
  has them (closed doors block), until objects can be interacted with.
- No prayers yet.
- Ranged weapons show their tab but cannot attack until 1.0.5. Staffs fight
  in melee; autocasting comes with magic.
- The combat interfaces and update blocks are only encoded for 317-protocol
  clients.
- PvP is on everywhere by default (`Combat.pvp_everywhere`), for testing.
