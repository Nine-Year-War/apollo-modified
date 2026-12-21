# Combat plugin

Player-versus-player melee and ranged combat, written as Ruby content on top
of a small set of engine hooks: the combat tab and its attack styles,
special attacks, equipment bonuses, ammo and projectiles, chasing, auto
retaliate, recovery, death and respawn. Prayers come from the `prayer`
plugin, which this one depends on. Current as of apollo-mod 1.0.5S.

## Words used

The plugin uses RuneScape's own terms, which are easy to mix up:

| Term | Meaning | Examples | Where |
|---|---|---|---|
| Combat style | How a character fights | melee, ranged (magic to come) | `melee.rb`, `ranged.rb` |
| Weapon class | A kind of weapon, with its own combat tab | scimitar, whip, bow | `weapons.rb` |
| Stance | One button on a combat tab | Scimitar "Lunge" | `weapons.rb` |
| Attack style | The kind of a stance: its boosts and trained skills | accurate, aggressive, rapid, longrange | `styles.rb` |
| Attack type | What a hit is checked against | `:stab`, `:slash`, `:crush`, `:magic`, `:ranged` | `weapons.rb` |
| Boost | Invisible levels an attack style adds | accurate: +3 Attack | `styles.rb` |
| Bonus | A number on the equipment tab | Rune scimitar: +45 slash | `equipment.rb` |
| Ammo type | What a ranged weapon fires | Rune arrow, Bolts, Bronze dart | `ammo.rb` |
| Special | A weapon's special attack, paid for with energy | Dragon dagger "Puncture" | `specials.rb` |

A scimitar's "Lunge (Controlled)" button is a stance whose attack type is
stab and whose attack style is controlled. A bow's "Accurate" button is a
stance whose attack type is ranged and whose attack style is "ranged
accurate" (+3 Ranged, training Ranged).

## Files

Scripts load in this order (see `plugin.xml`); each only uses the ones above
it, and the `prayer` plugin's `Prayer` module.

| File | Contents |
|---|---|
| `config.rb` | Tunable numbers and client ids: areas, timings, energy, experience rates, configs |
| `state.rb` | Per-character state in character attributes; registers what is saved |
| `styles.rb` | Attack styles: boosts, trained skills, rapid's speed and longrange's range |
| `formulas.rb` | Accuracy and max hit maths. Pure Ruby, unit tested |
| `equipment.rb` | Item bonuses, read from `data/item-bonuses.txt`, and each character's total, cached until the items worn change |
| `ammo.rb` | Every ammo type (arrows, bolts, thrown weapons): ids, ranged strength, graphics, and how its projectile flies |
| `weapons.rb` | Weapon classes, their tabs and stances, which items belong to which, their animations, and ranged weapons' range and ammo |
| `rules.rb` | Who may attack whom: Wilderness, single-way combat, logout lock |
| `specials.rb` | Special attack energy and every special attack |
| `chase.rb` | Moving towards a target: the clicked path, then following |
| `melee.rb` | The melee combat style: reach and the damage roll; the combat style interface |
| `ranged.rb` | The ranged combat style: range and line of sight, ammo, projectiles, when hits land |
| `death.rb` | The death animation, Retribution, and respawn |
| `hits.rb` | Hits in flight, landed by one task each tick |
| `combat.rb` | The per-tick `CombatAction`, attacks, specials in a fight, stuns, hit resolution |
| `tabs.rb` | The combat tab, auto retaliate and equipment bonuses, and their buttons; weapon stand/walk/run animations |
| `recovery.rb` | Special energy coming back, Hitpoints healing, boosts wearing off (Rapid Restore and Rapid Heal doubling them), spread over the ticks by player index |
| `commands.rb` | `::style`, `::retaliate`, `::combat`, and admin `::pvp` and `::heal` |

## How a fight runs

Every tick (600 ms) the engine handles incoming packets, then runs scheduled
tasks, then sends every client its updates:

1. Choosing **Attack** on a player sends a `PlayerActionEvent`; the
   `on :player_option` hook calls `Combat.start`, which checks `Rules` and
   the combat style (a ranged weapon needs ammo it can fire) and starts a
   `CombatAction`. Combat tab and prayer buttons arrive here too.
2. Hits in flight that land this tick land first (`hits.rb`).
3. Each tick the `CombatAction` checks the fight can go on, then asks the
   combat style whether the target is in reach: next to it with no wall
   between (melee), or within range and in sight (ranged). If so, it attacks
   when the weapon's timer allows. If not, it moves closer (`chase.rb`) and
   attacks on the same tick if that step brings it into reach: movement comes
   after tasks in a tick, so the reach is checked from where the step will
   land (`WalkingQueue#getNextPosition`), as RuneScape attacks on arrival.
   The weapon's timer only counts after an attack, never before the first.
4. `Combat.attack` takes the weapon's profile and the player's stance, and
   the special if one is switched on with enough energy. It plays the
   animation (and the special's graphics), rolls each hit with the combat
   style, cuts it for the target's protection prayer, and has the style
   launch it: melee hits land at once; ranged ones use ammo, show the draw
   graphic and projectiles, and land when the projectile does.
   `Combat.resolve_hit` applies the damage (hit splat and health bar),
   Smite and Redemption, the victim's block animation and the experience,
   and either kills the victim or makes it retaliate.

Everything an attack changes is sent to clients in the same tick.

Players act in PID order (`org.apollo.game.model.PidOrder`): their packets
are handled, and their `CombatAction`s run, lowest PID first, so on a tick
where two players attack each other the lower PID hits first. A target whose
PID comes first has already moved this tick, so the attacker sees where it
is going (`Combat.position_seen`). The order is shuffled every 100 to 150
ticks.

Attack animations are the cache's masked ones where the game has them, which
play on the upper body while the legs walk; the client would hold a player
still during a full-body one. Thrown weapons use the game's full-body throws.
See the top of `weapons.rb`.

## Chasing

`chase.rb` moves a fighter out of reach, for every combat style, as the
game does:

- **Clicking Attack** (or retaliating) walks the path the client itself
  walks to a player: the shortest way round anything in between, to a side
  of the target's tile (`PathFinder#find_object`). If there is none, the
  attacker says "I can't reach that!" and the fight ends.
- **Once the target moves**, the attacker follows it a step at a time,
  straight towards it: diagonally if it can, otherwise along x, otherwise
  along y. It does not look for a way round, so a tree, a rock or the corner
  of a wall stops it until the target comes back into the open, or the
  player clicks Attack again, which searches afresh. Players use this to
  escape and to make others stand still.

A chase costs one search per click, then a step or two a tick. A search that
finds no way is the dearest (about 0.1 ms: it explores everything in reach),
so it is remembered for `FAILED_SEARCH_TICKS`: a client sending Attack on an
unreachable, unmoved target every tick costs one search, not one a tick.

## Ranged

- **Reach**: within the weapon's range, counted the long way (a diagonal
  tile is 1 away), plus 2 on longrange, 10 at most; and in sight: nothing
  that blocks projectiles between (`CollisionMap#hasLineOfSight`, the game's
  line). A fence stops walking but not an arrow.
- **Ammo**: bows and crossbows fire what the ammo slot holds, if the weapon
  takes it; thrown weapons throw themselves; the crystal bow makes its own.
  Each shot uses one up.
- **Accuracy and max hit** use the Ranged level (with its style boost), the
  ranged attack bonus and the ammo's ranged strength, with the same formulas
  as melee.
- **Projectiles** fly at a set speed per kind (`Flight` in `ammo.rb`), sent
  to every player who can see the shooter (`World#sendProjectile`). The hit
  lands on the first tick after the projectile arrives, so the splat appears
  as it lands: an arrow takes 2 ticks up to 3 tiles away, 3 up to 9, 4
  beyond.
- **Hits in flight** wait in one queue (`hits.rb`) that one task lands each
  tick before anyone acts. They land even if the attacker has logged out or
  died, as a projectile in the air does; not if the victim has, and those at
  a victim are forgotten when it respawns.

## Under load

Written for 2000 players online at all times:

- One task lands every hit in flight, one drains every praying player, and
  recovery visits each player at a tick set by their index, spreading the
  work. These tasks guard each player's part (`Combat.safely`): the
  scheduler stops a task that raises for good, so one bad hit must not stop
  every hit on the server. Failures are logged.
- What only changes when equipment does (bonuses, the combat tab, the
  appearance) is worked out when the item in a slot changes, not on every
  shot.
- Measured: about 500 ranged attacks in a tick (2000 players attacking every
  4 ticks) take about 6 ms, the hits landing about 2.5 ms, and the prayer
  drain of 2000 praying players about 3 ms.

## Prayers in a fight

The `prayer` plugin owns the prayer book; combat asks it:

- `Prayer.multiplier(character, skill)`: the level multiplier for Attack,
  Strength and Defence (`Combat.level` applies it).
- `Prayer.reduce_damage(victim, combat_style, damage)`: a protection
  prayer against the attack's combat style lets 60% of another player's hit
  through. It is settled when the attack is made, so switching after an
  arrow is fired does not help.
- `Prayer.on_hit` (Smite, Redemption) as each hit lands, and
  `Prayer.retribution` and `Prayer.deactivate_all` when a character dies.
- `Prayer.active?(player, :rapid_restore)` and `:rapid_heal` for recovery.

## The combat interfaces

`tabs.rb` keeps the client's interfaces in step with the player:

- **On login** and **whenever the item in an equipment slot changes** (an
  inventory listener on the equipment), it switches sidebar tab 0 to the
  weapon's tab, writes the weapon's name and model, sets config 43 to the
  stance, shows or hides the special bar, and writes the bonuses on the
  equipment tab (only the lines that changed since the last time). It also
  sets the stand, walk and run animations of the weapon
  (`Weapons.apply_movement`). A change of amount only (an arrow fired, a
  dart thrown) changes nothing on them.
- **Style buttons** set config 43 in the client by themselves; the server
  records the index as the player's stance.
- **The special bar** reads configs 300 (energy, in tenths of a percent) and
  301 (switched on). Clicking it calls `Specials.clicked`.
- **Auto retaliate** is config 172 (0 on, 1 off), set by buttons 150 and 151
  on the player controls tab.

The ids come from the 377 cache, which the client runs.
`org.apollo.tools.InterfaceDumper` lists them
(`java -cp target/apollo.jar:target/lib/* org.apollo.tools.InterfaceDumper 377 2423`),
and `TestCombatPlugin` checks every id the plugin uses against the cache.

## Adding and removing content

**An item's bonuses.** Edit its line in `data/item-bonuses.txt` (id, then
twelve numbers). Items not listed have none. To read bonuses from somewhere
else, set `Combat::Equipment.source` to any object with `bonuses(item_id)`
returning a `Combat::Bonuses`.

**A weapon.** If its name matches a rule in `Weapons::RULES` it already has a
class. Otherwise add a rule: a name pattern, the class, and any overrides
(`speed:`, `block_animation:`, `movement:` for the stand/walk/run
animations, either `attack_animation:` for every stance or
`attack_animations:` with one per stance in button order, as the dragon
dagger has, and for ranged weapons `range:` and `ammo:`). Rules are checked
in order, so put specific names first.

**Ammo.** Add an `AmmoType` to `Ammo::TYPES`: its item ids, kind (`:arrow`
with a tier, `:bolt`, `:thrown`...), ranged strength, draw and projectile
graphics, and `Flight`. A weapon fires it if its `ammo:` set holds the ids
(`Ammo.ids(kind, max_tier)`).

**A weapon class.** Add it to `Weapons::CLASSES` with its tab's ids (dump the
tab with `InterfaceDumper`) and its stances, in button order (config 43's
value is the index). The test checks the ids.

**A special attack.** Add a `Special` to `Specials::BY_ITEM`: its energy,
kind (`:attack`, `:instant`, `:shove` or `:self`), animation and graphics,
accuracy and damage multipliers, how many attack rolls it makes (the best
counts), its outcome (`:roll`; `:always_hits`, as the magic longbow's; or
`:all_or_nothing`, as the whip's), number of hits (a ranged special fires a
projectile for each), a ranged special's `projectile:` graphic, and
optionally a shout, an `effect:` (a Proc called with the attacker and the
target when it is made) and an `on_hit:` (called with the attacker, the
victim and the damage as each hit lands). The weapon's tab must have a
special bar.

**An attack style.** Add an `AttackStyle` to `Styles::ALL` and name it in
the stances that use it.

**Animations and graphics.** Every id must be one the client's cache has:
the client looks them up without checking. `TestClientIds` checks them all.

**A combat style (magic).** Write a module answering what `Melee` and
`Ranged` answer (see the top of `melee.rb`): `NAME`, `in_reach?`,
`approach`, `refusal`, `shots`, `roll`, `launch` (returning the ticks until
the hits land) and `max_hit`, and return it from `Combat.combat_style_for`
for weapon classes whose `combat_style` names it. Hits go through
`Combat.resolve_hit`, so experience, prayers, retaliation and death come
for free.

**A rule.** Add a check to `Rules.refusal`, which returns the message to show
or nil. It runs when a fight starts and on every tick of it.

**State.** Add a key to `State` (and to `State::FIGHT` if it should be
cleared on respawn, or `State::SAVED` if it should be saved with the player).
Read and write it with `State.get` and `State.set`. Saved values must be
integers, booleans or strings.

**Removing the plugin.** Delete or move this folder. Nothing else depends on
it: the logout button checks `defined?(Combat)` before asking about the
combat lock, and the prayer plugin checks before asking for the prayer bonus.
Players' saved combat settings stay in their save files, unused.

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
`#collision_map` (`reached_object`, `traversable`, `has_line_of_sight`),
`#path_finder` (`find_object`), `#send_projectile`; `Projectile`;
`SavedAttributes`; `InventoryAdapter`; the events `SetPlayerActionEvent`,
`SwitchTabInterfaceEvent`, `SetInterfaceTextEvent`,
`SetInterfaceItemModelEvent`, `SetInterfaceHiddenEvent` and `ConfigEvent`.
Ruby (`bootstrap.rb`): `on :login`, `on :player_option`, `on :event`,
`schedule`.

## Testing

Tests in `test/org/apollo/plugins` load the combat and prayer scripts into
JRuby (`CombatScripts`; the game's hooks are replaced by ones that do
nothing, so every script but `commands.rb` loads):

- `TestCombatPlugin`: the formulas (including the best-of-two hit chance),
  styles, bonus table, weapon classes, rules and animations, stance buttons,
  specials, their rolls and effects, the bonus cache, which bonus lines are
  sent, how recovery is spread, and Wilderness levels. When `data/fs/377` is
  present it also checks every interface, button and config id.
- `TestCombatTiming`, `TestRangedCombat` and `TestChasing` fight two players
  through the real `CombatAction`, scheduler and walking queues, tick by tick
  (`CombatHarness`): attacks on the click and on arrival, PID order, walls;
  range, line of sight, fences, ammo, hit delays, rapid, specials, hits
  landing after a logout; chasing round a wall on a click and getting stuck
  behind it when following.
- `TestPrayer`: the prayer book, switching, drain, boosts, protection, head
  icons, Smite, Redemption, Retribution, rapid recovery, death and burying.
- `TestClientIds`: every animation and graphic the plugins send, and the
  prayer tab, against the client's (377) cache.

Run the tests with `./mvnw test`.

## Limits

- No NPCs or ground items: no drops on death, and ammo is used up rather
  than dropped under the target. Doors stay as the cache has them (closed
  doors block), until objects can be interacted with.
- Single-way combat only, so nothing needs multi-combat (the rune
  thrownaxe's Chainhit, Retribution hitting several players).
- The crystal bow does not degrade, and Protect Item does nothing yet (there
  are no drops).
- Staffs fight in melee; autocasting and magic come next.
- The combat interfaces and update blocks are only encoded for 317-protocol
  clients.
- PvP is on everywhere by default (`Combat.pvp_everywhere`), for testing.
