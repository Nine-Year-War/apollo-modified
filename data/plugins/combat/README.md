# Combat plugin

Player-versus-player melee, ranged and magic combat, written as Ruby content
on top of a small set of engine hooks: the combat tab and its attack styles,
special attacks, equipment bonuses, ammo and projectiles, casting spells and
autocasting them, multi-way combat, poison, chasing, auto retaliate, skulls,
and death: the items it costs and the respawn.
Prayers come from the `prayer` plugin, spells, runes and spellbooks from the
`magic` plugin, and the Wilderness and multi-way zones from the `areas`
plugin; this one depends on all three. Current as of apollo-mod 1.0.6S.

## Words used

The plugin uses RuneScape's own terms, which are easy to mix up:

| Term | Meaning | Examples | Where |
|---|---|---|---|
| Combat style | How a character fights | melee, ranged, magic | `melee.rb`, `ranged.rb`, `magic.rb` |
| Weapon class | A kind of weapon, with its own combat tab | scimitar, whip, bow | `weapons.rb` |
| Stance | One button on a combat tab | Scimitar "Lunge" | `weapons.rb` |
| Attack style | The kind of a stance: its boosts and trained skills | accurate, aggressive, rapid, longrange | `styles.rb` |
| Attack type | What a hit is checked against | `:stab`, `:slash`, `:crush`, `:magic`, `:ranged` | `weapons.rb` |
| Boost | Invisible levels an attack style adds | accurate: +3 Attack | `styles.rb` |
| Bonus | A number on the equipment tab | Rune scimitar: +45 slash | `equipment.rb` |
| Ammo type | What a ranged weapon fires | Rune arrow, Bolts, Bronze dart | `ammo.rb` |
| Special | A weapon's special attack, paid for with energy | Dragon dagger "Puncture" | `specials.rb` |
| Spell | A combat spell from a spellbook | Fire Wave, Ice Barrage | `magic/spells.rb` (the magic plugin) |
| Autocast | A staff's chosen spell, cast in place of its attacks | "Attack with Fire Wave" | `autocast.rb` |

A scimitar's "Lunge (Controlled)" button is a stance whose attack type is
stab and whose attack style is controlled. A bow's "Accurate" button is a
stance whose attack type is ranged and whose attack style is "ranged
accurate" (+3 Ranged, training Ranged).

## Files

Scripts load in this order (see `plugin.xml`); each only uses the ones above
it, the `prayer` plugin's `Prayer` module and the `magic` plugin's `Magic`
module. Inside `module Combat`, `Magic` is the combat style (`Combat::Magic`)
and `::Magic` the magic plugin.

| File | Contents |
|---|---|
| `config.rb` | Tunable numbers and client ids: timings, poison, energy, experience rates, configs |
| `state.rb` | Per-character state in character attributes; registers what is saved |
| `styles.rb` | Attack styles: boosts, trained skills and experience rates, rapid's speed and longrange's range, and the style spells are cast in |
| `formulas.rb` | Accuracy and max hit maths. Pure Ruby, unit tested |
| `equipment.rb` | Item bonuses, read from `data/item-bonuses.txt`, and each character's total, cached until the items worn change |
| `ammo.rb` | Every ammo type (arrows, bolts, thrown weapons): ids, ranged strength, graphics, and how its projectile flies |
| `weapons.rb` | Weapon classes, their tabs and stances, which items belong to which, their animations, and ranged weapons' range and ammo |
| `rules.rb` | Who may attack whom, by where they stand, and where players may fight at all: the Wilderness, arenas, single-way and multi-way combat; who else an area attack hits; the logout lock |
| `specials.rb` | Special attack energy and every special attack |
| `chase.rb` | Moving towards a target: the clicked path, then following |
| `melee.rb` | The melee combat style: reach and the damage roll; the combat style interface |
| `ranged.rb` | The ranged combat style: range and line of sight, ammo, projectiles, when hits land |
| `magic.rb` | The magic combat style: casting a spell (runes, accuracy, splashes, missiles, impacts), what spells do when they land (freezes, lowered stats, Tele Block, healing), Charge, and the spell-on-player packet |
| `skulls.rb` | Who is skulled, and for how long |
| `drops.rb` | What a player keeps when they die, and where the rest lands and whose it is |
| `poison.rb` | Poison: what inflicts it, what it does, immunity |
| `death.rb` | Who gets a kill, the death sequence, Retribution, and respawn |
| `hits.rb` | Hits in flight, landed by one task each tick, and spells' impact graphics timed to their arrival |
| `combat.rb` | The per-tick `CombatAction`, attacks, specials in a fight, spells cast once from the spellbook, stuns, hit resolution |
| `attack_option.rb` | "Attack" on the right-click menu, only where players may fight |
| `tabs.rb` | The combat tab, auto retaliate and equipment bonuses, and their buttons; weapon stand/walk/run animations |
| `autocast.rb` | A staff's autocast: the "Attack with" box, "Choose Spell" and its menus of spells, config 108 |
| `antipoison.rb` | Drinking antipoison potions |
| `recovery.rb` | Special energy coming back, spread over the ticks by player index. (Hitpoints and other skills go back to normal by themselves: that is the engine's `SkillNormalizationTask`) |
| `commands.rb` | `::style`, `::retaliate`, `::combat`, and admin `::pvp` and `::heal` |

## How a fight runs

Every tick (600 ms) the engine handles incoming packets, then runs scheduled
tasks, then sends every client its updates:

1. Choosing **Attack** on a player sends a `PlayerActionEvent`; the
   `on :player_option` hook calls `Combat.start`, which checks `Rules` and
   the combat style (a ranged weapon needs ammo it can fire, a spell its
   runes) and starts a `CombatAction`. Casting a spell from the spellbook on
   a player sends a `MagicOnPlayerEvent`, which starts one with the spell.
   Combat tab, autocast and prayer buttons arrive here too.
2. Hits in flight that land this tick land first (`hits.rb`), and the
   impacts of spells landing next tick are shown.
3. Each tick the `CombatAction` checks the fight can go on, then asks the
   combat style whether the target is in reach: next to it with no wall
   between (melee), or within range and in sight (ranged and magic). If so,
   it attacks when the weapon's timer allows. If not, it moves closer
   (`chase.rb`) and attacks on the same tick if that step brings it into
   reach: movement comes after tasks in a tick, so the reach is checked from
   where the step will land (`WalkingQueue#getNextPosition`), as RuneScape
   attacks on arrival. The weapon's timer only counts after an attack, never
   before the first.
4. `Combat.attack` takes the weapon's profile and the player's stance, and
   the special if one is switched on with enough energy. It plays the
   animation (and the special's graphics), rolls each hit with the combat
   style, cuts it for the target's protection prayer, and has the style
   launch it: melee hits land at once; ranged ones use ammo, show the draw
   graphic and projectiles, and land when the projectile does.
   `Combat.resolve_hit` applies the damage (hit splat and health bar),
   Smite and Redemption, the victim's block animation and the experience,
   and either kills the victim or makes it retaliate. With magic,
   `Magic.cast` casts the spell instead (see below).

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
  Each shot uses one up, which lands under the target with its hit unless
  it breaks (`AMMO_BREAK_CHANCE`, one in five): the shooter's to pick up,
  joining their pile there (the engine's `GroundItems`). The crystal bow's
  arrows vanish.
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

## Magic

Spells are cast from the spellbook on a player, or autocast with a staff.
The magic plugin has the spells, runes and spellbooks; `magic.rb` casts them:

- **A spell cast from the spellbook** is the fight's next attack, once: the
  player walks into reach if they must, casts when their attack timer
  allows, and then stops, unless they autocast, when the fight goes on with
  the autocast spell. Cast on the target already being fought, the fight
  goes on with the spell as its next attack.
- **Reach**: 10 tiles, the long way, in the line of sight, as ranged.
- **Before every cast**: the spellbook, levels, staff and runes
  (`::Magic.refusal`), so a fight stops when the runes run out. Some spells
  refuse a target: Crumble Undead never hits a player, a curse needs a stat
  not lowered already ("Your foe's attack has already been weakened."), Tele
  Block a player not already blocked.
- **Speed**: every spell takes 5 ticks, whatever the staff. The attack timer
  is shared with the weapon's.
- **Casting** uses the runes up, plays the animation and cast graphic, gives
  the spell's experience (hit or miss) and stops the caster where this
  tick's step takes them (`WalkingQueue#stopAfterNextMove`).
- **Accuracy**: the Magic level and magic attack bonus against, for a player,
  70% of their Magic level and 30% of their Defence (with their stance's
  boost, none while autocasting) and their magic defence bonus.
- **A miss splashes**: the splash graphic, no damage, no hit splat, no
  effect. The target still counts as attacked, and fights back.
- **Damage**: 0 to the spell's max hit, cut by Protect from Magic (60% gets
  through). Magic Dart's max hit is 10 plus a tenth of the Magic level;
  chaos gauntlets add 3 to bolts; with Charge, a god spell cast wearing the
  god's cape hits up to 30. Damage trains Magic at 2 experience a point.
- **When it lands**: the missile leaves on the spell's release cycle (51,
  Iban Blast 60) and flies 5 cycles a tile, and the hit lands on the first
  tick after it arrives: 2 ticks next to the target, 3 up to 7 tiles away,
  4 beyond. Bursts, barrages and god spells strike without a missile but
  land as if one flew.
- **The impact** (or splash) graphic is shown on the tick before the hit
  lands, with the delay that has the client play it on the cycle the
  missile arrives. A character shows one graphic at a time, so sent any
  earlier it would be replaced by the target's own (casting, drawing an
  arrow) whenever they did something in between.
- **Effects**, when a spell hits (even for 0):
  - Freezing (Bind 8 ticks, Snare 16, Entangle 24, ice 8 to 32): the engine
    holds the target where it stands (`Character#holdMovement`), half as
    long with Protect from Magic. Its walking queue drops every step, its
    client's clicks too ("A magical force stops you from moving."), and
    chasing waits. A frozen fighter still attacks whatever is in reach. A
    player cannot be frozen again until 5 ticks after a freeze ends.
  - Lowering a stat not already lowered: the curses (5% or 10%), shadow
    spells (Attack, 10% or 15%), Claws of Guthix (Defence) and Flames of
    Zamorak (Magic), rounded up. They recover as other drained stats do.
  - Saradomin Strike drains a Prayer point; blood spells heal the caster a
    quarter of the damage dealt.
  - Smoke spells poison one time in four: for 2 from a rush or burst, 4 from
    a blitz or barrage.
  - Tele Block: 500 ticks (5 minutes), half with Protect from Magic. The
    magic plugin asks before every teleport (`Teleports.refuse`).
- **Charge** (cast on oneself, 80 Magic) lasts 600 ticks; "Your magical
  charge fades away." when it ends.
- Freezes, Tele Block and Charge end on death.

## Where players may fight

In the Wilderness, against players whose combat level differs by no more than
the Wilderness level of the shallower of the two; and in arenas, against
anyone. Nowhere else.

- `Rules.place_refusal(attacker, victim)` says whether two may fight where
  they stand. It is asked every tick, and before every attack about the tiles
  the attack is made **between**, after this tick's steps (see PID order
  above). A target whose turn came first and who has stepped out is safe; an
  attacker cannot step out and hit from there.
- **A fight ends** when either steps out. Hits in the air land, but a victim
  who may not fight back from where it is does not turn round to.
- **"Attack"** is on the menu where `Rules.fighting_ground?` says so. The
  client is told at the end of the tick in which that changes. It is only
  what is shown: the rules are asked whatever the client sends.
- **For testing**, `@pvp_everywhere = true` in `config.rb` allows fighting
  everywhere but in safe spots, and so does admin `::pvp` until the server
  restarts. Skulls and the loss of items then come with it, everywhere.

The warning on the way in is the areas plugin's.

## Multi-way combat

Where the areas plugin says an area is `multi`, any number may fight one.
Everywhere else, whilst two players fight, nobody else may attack either.

- Each is protected **where they stand**, and it is asked before every
  attack: a crowd cannot follow its victim out of a multi-way area and go on.
- **Bursts and barrages** hit the target and up to 8 more round it
  (`AREA_SPELL_TARGETS`), each with its own accuracy roll, damage and effect:
  one Ice Barrage can freeze nine players. It costs one spell's runes, and
  counts as an attack on each, for skulls too.
- **Retribution** hits everyone next to the player who dies, not only their
  killer. In either kind of combat it leaves out anyone the player could not
  have attacked from there, such as a killer over the Wilderness's edge.
- `Rules.others_near(attacker, character, limit)` says who those are, for any
  attack that hits several: those the attacker may attack, in multi-way
  combat, not dying. It looks only through the players the character can see,
  so it costs the same however many are online.
- **Arenas** (`pvp: true`) let anyone inside fight, whatever their levels,
  without a skull. **Safe spots** (`pvp: false`) let nobody.

## Poison

`Combat::Poison` works on any character, from any source:

```ruby
Combat::Poison.inflict(victim, 6, attacker) # first hit 6, and whose it is
Combat::Poison.inflict(player, 2)           # a trap: nobody's
Combat::Poison.cure(player)
Combat::Poison.protect(player, 5)           # cured, and immune for 5 periods
```

- It hurts every 18 seconds (`POISON_TICKS`), five times for each amount: 6,
  6, 6, 6, 6, 5 and so on down to 1.
- Stronger poison takes over; weaker, or as strong, does nothing.
- **Weapons and ammo** poison by the mark after their names, when they do
  damage:

  | | (p) | (+) | (s) | (kp) | Chance |
  |---|---|---|---|---|---|
  | Melee weapons | 4 | 5 | 6 | 6 | 1 in 4 |
  | Arrows, bolts, thrown weapons | 2 | 3 | 4 | | 1 in 8 |

- **Antipoison** cures and keeps poison off for a minute and a half,
  superantipoison 6 minutes, antidote+ 9 and antidote++ 12.
- Whoever poisoned a player gets the credit for the damage, and the kill,
  whilst they are online. Being hurt by poison is not being in a fight: it
  does not stop anyone logging out.
- It is saved, immunity too, and waits whilst its player is away. Dying cures
  it.
- Those poisoned wait in one queue by the tick they are next hurt, so a tick
  costs only those it hurts.

## Autocasting

The staff tab (interface 328) has an "Attack with" box with the spell's name
under its three stances, and a "Choose Spell" button. "Choose Spell" shows a
menu of spells in place of the tab: the modern combat spells (1829), the
Slayer's staff's (12050: Magic Dart, Crumble Undead and the waves), or, on
the Ancient book and only with the Ancient staff, Ancient Magicks (1689).
Choosing a spell needs its levels; "cancel" goes back.

Client config 108 draws the box: 0 no spell (greyed), 2 a spell chosen, 3
autocasting (lit). The box and the stances are one group: autocasting sets
config 43 to -1, so no stance is lit, and clicking a stance goes back to
fighting with the staff, the spell kept, for the box to switch on again. The
spell is forgotten when the weapon or the spellbook changes, and at logout.

## Skulls

- Whoever attacks first is the aggressor, and is skulled for 20 minutes
  (`SKULL_TICKS`), whatever they attack with: `Combat.begin_attack` tells
  `Skulls.attacked`. Attacking someone new starts the time again.
- Fighting back never skulls, for 20 minutes after the aggressor's last
  attack. Who attacked whom is kept by name, so logging out does not turn
  the player attacked into the aggressor; a server restart does.
- The skull is a head icon (`Player#setSkulled`, bit 0), shown with any
  prayer's.
- What is saved is the ticks left. They do not run down whilst the player is
  away. One task counts every skull down, 10 ticks at a time.
- Dying takes the skull away.

## Death

From the killing blow, on tick 0:

1. At once: how many items the player keeps is settled, any window closes,
   the prayers go out, and Retribution strikes back.
2. Tick 1: the death animation. Until the respawn the engine ignores
   everything the player sends but buttons and chat, so they cannot drop,
   bank or move what they are about to lose; and they cannot leave the
   world, not even by closing the client.
3. Tick 5 (`DEATH_TICKS`): the items land, and the player respawns at home,
   in Edgeville (`RESPAWN_POSITION` in `config.rb`).

What it costs (`drops.rb`):

- A player keeps their 3 most valuable items (`KEPT_ITEMS`), or none if
  skulled, and one more with Protect Item, by the cache's values. One of a
  stack counts as an item. They end up in the inventory.
- The rest, worn or carried, lands where the player died, with bones. It
  belongs to the player who dealt the most damage (`Credit` in `death.rb`),
  whoever landed the last blow; damage from before the victim last went a
  minute unhurt does not count. Like any drop it is theirs alone for a
  minute, and everyone's for two more.
- Items that cannot be traded (`data/untradeable-items.txt`) stay the dead
  player's: nobody else sees them, and they lie there for 3 minutes.
- If the tile is full (128 items), items land on the nearest tiles with room
  that can be walked to, up to 3 steps away. If those are full too they are
  lost, and logged: kept, filling the ground would be a way not to lose
  anything.
- **No item is doubled.** The kept and the lost are worked out from one
  copy, then both inventories are emptied, then the items land, all in one
  step on the game thread. The player is saved at the end of that tick
  (`Player#requestSave`), so a crash after someone takes the items cannot
  leave them with both.
- A player who is dying when the server stops comes back respawned with
  their items: they never landed.

Whatever goes wrong, a death ends in a respawn. The blow that takes the last
hitpoint starts the death whatever else fails (`Combat.hurt`), a tick of it
that fails is followed by the next, and items are lost once or not at all. Should
a player be left dead all the same, it is noticed within 6 seconds
(`Combat.notice_death`): they respawn with everything they had, and it is logged.

## Under load

Written for 2000 players online at all times:

- One task lands every hit in flight (and shows the impacts of the spells
  landing next), one drains every praying player, and special energy (like the
  engine's healing) comes back on a tick set by each player's index, spreading
  the work. Freezes and stuns
  are held by the engine, not by a task each, and a frozen fighter does not
  search for a path. The only task magic adds is one per Charge, to say
  when it fades. These tasks guard each player's part (`safely`, in
  `bootstrap.rb`), so one bad hit costs nobody else theirs, and then the whole
  of what they do on a tick: the scheduler stops a task that raises for good.
  Failures are logged. A new task that serves more than one player must do
  both.
- What only changes when equipment does (bonuses, the combat tab, the
  appearance) is worked out when the item in a slot changes, not on every
  shot.
- Runes are counted and taken by the inventory in Java
  (`Inventory#getAmount`, `Inventory#take`), a call for each kind of rune,
  not by reading 28 slots into Ruby.
- Measured: about 500 ranged attacks in a tick (2000 players attacking every
  4 ticks) take about 6 ms, the hits landing about 2.5 ms, and the prayer
  drain of 2000 praying players about 3 ms. 2000 players casting every 5
  ticks (400 casts a tick, rune checks included) take about 6 to 8 ms, and
  their spells landing about 3 to 4 ms.
- 250 Ice Barrages on one tick, hitting 9 players each, take about 28 ms, and
  their 2250 hits landing about 6 ms. Poison hurting 2000 players on one tick
  takes about 15 ms; with nobody due it costs nothing to speak of.
- Skulls: 2000 players all attacking on one tick add about 1 ms, and
  counting down 1000 skulls takes about 1 ms, every 10 ticks. 20 deaths on
  one tick, with 38 items each, take about 2 ms, and all 2000 players dying
  at once about 0.23 s.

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
- **Style buttons** set config 43 in the client by themselves. The server
  records the index as the player's stance, and answers with the config
  (`Tabs.show_style`): what a client was last sent is what it is put back to
  when a click is lost. `::style` does the same.
- **The special bar** reads configs 300 (energy, in tenths of a percent) and
  301 (switched on). Clicking it calls `Specials.clicked`.
- **Auto retaliate** is config 172 (0 on, 1 off), set by buttons 150 and 151
  on the player controls tab, and answered in the same way.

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

**A spell.** Add it to `Magic::Spells::ALL` in the magic plugin (see the
top of `spells.rb`), and its effect, if it is a new kind, to
`Combat::Magic.affect`. `TestMagic` checks it against the client's
spellbook.

**A poisoned weapon.** Name it like the game does, with the mark last
("Dragon dagger(s)"), or call `Poison.inflict` from a special's `on_hit:`.

**A combat style.** Write a module answering what `Melee` and `Ranged`
answer (see the top of `melee.rb`): `NAME`, `in_reach?`, `approach`,
`refusal`, `shots`, `roll`, `launch` (returning the ticks until the hits
land) and `max_hit`, and return it from `Combat.combat_style_for`. Hits go
through `Combat.resolve_hit`, so experience, prayers, retaliation and death
come for free.

**Damage from anything else**, such as a trap: `Combat.hurt`. Never call
`Character#damage` alone, which leaves whoever it kills without a death.

**A rule.** Add a check to `Rules.refusal`, which returns the message to show
or nil. It runs when a fight starts and on every tick of it.

**State.** Add a key to `State` (and to `State::FIGHT` if it should be
cleared on respawn, or `State::SAVED` if it should be saved with the player).
Read and write it with `State.get` and `State.set`. Saved values must be
integers, booleans or strings.

**Removing the plugin.** Delete or move this folder, and the `cmd-teleport`
plugin's too: it depends on this one, as `::home` asks whether the player is in
a fight. Nothing else does: the prayer plugin checks `defined?(Combat)` before
asking for the prayer bonus or whether a player is dying, and the magic plugin
before forgetting an autocast spell. Players' saved combat settings stay in
their save files, unused.

## Public API

Other plugins may call:

- `Combat.start(attacker, victim, spell = nil)`: start a fight, if the rules
  allow it, or cast a spell at the victim.
- `Combat.logout_locked?(player)`: whether the player fought too recently to
  log out, or is dying. The plugin's `on :logout` hook says so to the engine,
  which asks before the logout button works, and each tick once a client has
  closed: a player in a fight stays in the world, for up to a minute, until
  they could have logged out. `::home` (the cmd-teleport plugin) asks it too.
- `Combat.dying?(character)`, `Combat.stunned?(character)`,
  `Combat.stun(character, ticks)`, `Combat.teleblocked?(character)`,
  `Combat.restore_stats(character)`, `Combat.respawn(character)`.
- `Combat.hurt(victim, source, damage, type = nil)`: damage a character, whoever
  or whatever by, and start its death if that kills it. Gives back the damage
  dealt.
- `Combat.kill(victim, killer)`: start a death, by a player or by nobody
  (nil: the items are then the victim's own to come back for).
- `Combat::Skulls.skulled?(player)`, `skull(player, ticks)` and
  `unskull(player)`, and `Combat::Drops.kept_count(player)`.
- `Combat::Magic.frozen?(character)` and `Combat::Autocast.reset(player)`
  (the magic plugin calls it when the spellbook changes).
- `Combat::Equipment.bonuses_for(character)`,
  `Combat::Weapons.profile_for(character)`,
  `Combat::Specials.energy(player)` and `set_energy(player, percent)`.
- `Combat::Poison.inflict`, `cure`, `protect`, `poisoned?` and `immune?`.
- `Combat::Rules.others_near(attacker, character, limit)`.

Run energy is not the plugin's: it belongs to the engine
(`Player#getRunEnergy`, see `org.apollo.game.model.RunEnergy`), which the
dragon scimitar's special and respawning use.

Everything else is internal and may change between versions.

## Engine hooks it relies on

Java: `Character#damage`, `#dead?`, `#interact_with`, `#reset_interaction`,
`#force_chat`, `#play_graphic`, `#get_attribute`/`#set_attribute`, `#action`,
`#hold_movement`/`#release_movement`/`#movement_held?`, `#busy?`;
`WalkingQueue#next_position` and `#stop_after_next_move`;
`Player#run_energy`, `#movement_animations=`, `#skulled=`, `#request_save`,
`#interface_set`; `World#tick`,
`#collision_map` (`reached_object`, `traversable`, `has_line_of_sight`),
`#path_finder` (`find_object`), `#send_projectile`, `#get_players_near`;
`Projectile`;
`Inventory#get_amount` and `#take`; `World#ground_items` (`drop`);
`ItemDefinition#value`, `UntradeableItems`; `SavedAttributes`;
`InventoryAdapter`;
the events `MagicOnPlayerEvent`, `WalkEvent`, `SetPlayerActionEvent`,
`SwitchTabInterfaceEvent`, `SetInterfaceTextEvent`,
`SetInterfaceItemModelEvent`, `SetInterfaceHiddenEvent` and `ConfigEvent`.
Ruby (`bootstrap.rb`): `on :login`, `on :logout`, `on :player_option`,
`on :event`, `schedule`, `safely`.

## Testing

Tests in `test/org/apollo/plugins` load the areas, prayer, magic and combat
scripts into JRuby (`CombatScripts`; the game's hooks are replaced by ones
that do nothing, so every script but the `commands.rb` files loads):

- `TestCombatPlugin`: the formulas (including the best-of-two hit chance),
  styles, bonus table, weapon classes, rules and animations, stance buttons,
  specials, their rolls and effects, the bonus cache, which bonus lines are
  sent, how special energy coming back is spread, and Wilderness levels. When `data/fs/377` is
  present it also checks every interface, button and config id.
- `TestCombatTiming`, `TestRangedCombat` and `TestChasing` fight two players
  through the real `CombatAction`, scheduler and walking queues, tick by tick
  (`CombatHarness`): attacks on the click and on arrival, PID order, walls;
  range, line of sight, fences, ammo, hit delays, rapid, specials, hits
  landing after a logout; chasing round a wall on a click and getting stuck
  behind it when following.
- `TestPrayer`: the prayer book, switching, drain, boosts, protection, head
  icons, Smite, Redemption, Retribution, rapid recovery, death and burying.
- `TestMagic`: every spell and autocast button against the client's
  spellbooks and menus, runes, what casting needs, and fights: casting on a
  click and on arrival, hit delays, impact timing, splashes, Protect from
  Magic, max hits, freezing, curses, Tele Block, the Ancient spells,
  autocasting and the Ancient altar.
- `TestDeath`: who is skulled and for how long, what is kept with and without
  a skull and Protect Item, whose the rest is, full tiles, two players
  killing each other, deaths that go wrong at every step, and 200 random
  deaths after which every item is accounted for.
- `TestMultiCombat`: who may join a fight, leaving a multi-way area in the
  middle of one, bursts and barrages on a crowd and who they leave out,
  Retribution, arenas and safe spots.
- `TestWilderness`: fights whose players step out, in either order, arrows
  that land outside, the "Attack" option, and the areas plugin's warning.
- `TestPoison`: how it wears off, what inflicts it, the potions, credit for a
  kill, and logging out poisoned.
- `TestClientIds`: every animation and graphic the plugins send (every
  spell's too), and the prayer tab, against the client's (377) cache.
- `TestServer` (in `test/org/apollo`) has two clients fight on the whole
  server, with the plugins as they are installed: the logout lock, closing
  the client in a fight, a fight to the death (what a dying player sends, the
  drops, the save, and coming back skulled), being refused a fight outside the
  Wilderness, stats recovering over time, and `::home`, refused after a fight.
- `TestServerPlugins` (there too) uses every command and every other hook of the
  plugins as a client does. A new hook fails it until a test there uses it.

Run the tests with `./mvnw test`.

## Limits

- No NPCs. Doors stay as the cache has them (closed doors block): they cannot
  be opened yet.
- Five special attacks are not in: those of the rune thrownaxe, rune claws,
  dragon axe, dragon two-handed sword and Darklight.
- The Barrows sets do nothing more when worn complete.
- Players cannot put poison on a weapon themselves (using a weapon poison on
  it): the packet for using one item on another is not read yet.
- The crystal bow does not degrade.
- There is no screen showing what would be kept on death: the 377 cache has
  none.
- Freezes and Tele Block end at logout.
- The combat interfaces and update blocks are only encoded for 317-protocol
  clients.
