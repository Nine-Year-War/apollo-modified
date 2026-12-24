# Magic plugin

The Magic skill: runes, combination runes and elemental staffs, the modern
and Ancient spellbooks with every spell in them, what casting a spell needs,
teleports, alchemy and the other spells not cast in a fight, and switching
spellbooks at the Ancient altar. Current as of apollo-mod 1.0.6S.

Casting spells in a fight, autocasting and what spells do when they hit
belong to the combat plugin (`combat/magic.rb` and `combat/autocast.rb`),
which depends on this one. This plugin depends on the areas plugin, which
says where players cannot teleport, and on the prayer plugin, whose altar
code walks a player to the Ancient altar and the obelisks.

## Files

| File | Contents |
|---|---|
| `runes.rb` | Rune ids and names, combination runes, the staffs that give runes; counting and using up runes |
| `spells.rb` | Every combat spell of both books, and Charge: levels, runes, staffs, animations, graphics, max hits, experience, effects, autocast buttons |
| `spellbooks.rb` | The player's spellbook (saved), shown on the magic tab at login, and switching it |
| `casting.rb` | What casting needs (`Magic.refusal`), and using the runes up |
| `utility.rb` | Every spell not cast in a fight: levels, runes, items, experience, animations; casting them (`Utility.cast`), and casting at something from afar |
| `teleports.rb` | Teleporting, by a spell or anything else, and what stops it |
| `teleother.rb` | Teleother: the offer, and its answer |
| `items.rb` | Alchemy, Superheat Item, the Enchant spells, Bones to Bananas and Peaches |
| `telekinetic_grab.rb` | Telekinetic Grab |
| `orbs.rb` | Charging orbs at the obelisks |
| `altar.rb` | The Ancient altar: praying there switches between the books |
| `commands.rb` | Admin `::spellbook [modern\|ancient]` |

## Spells

The 48 combat spells of the 377 cache's spellbooks, and Charge:

- **Modern** (interface 1151): the strikes, bolts, blasts and waves; Confuse,
  Weaken, Curse, Vulnerability, Enfeeble and Stun; Bind, Snare and Entangle;
  Crumble Undead, Iban Blast, Magic Dart, Saradomin Strike, Claws of Guthix,
  Flames of Zamorak and Tele Block.
- **Ancient Magicks** (interface 12855): the rushes, bursts, blitzes and
  barrages of smoke, shadow, blood and ice.

Each spell's level, runes and staff are the cache's own. The client lights a
spell up on the spellbook by running scripts on its button that count the
runes, the staff and the level, and `TestMagic` checks `spells.rb` and
`runes.rb` against every one of those scripts. So a spell the client shows
as ready is exactly one the server lets the player cast. Magic Dart needs 55
Slayer as well as 50 Magic, as its button says.

Animations and graphics follow 2006Scape's `MagicData` (GPL-3.0), checked
against the cache. Each element's cast, missile and impact graphics are one
set, told apart by their colours in the cache. Two differ from 2006Scape:
Stun's impact (175, the set's own) and Blood Rush's missile (372; every rush
has one). Max hits, experience and the durations of effects are the
commonly documented ones for the game of the time.

## Spells not cast in a fight

All 35 of them: 16 teleports, 3 Teleothers, both alchemies, Superheat Item, 6
Enchants, 4 orbs, Bones to Bananas and Peaches, and Telekinetic Grab.
`TestMagic` checks them against the client's scripts too, and that no button
on either spellbook is missing.

Each names an effect, and a script says what the effect does:

```ruby
Magic::Utility.effect(:alchemy) { |player, spell, slot| ... }
```

`Utility.cast` checks what they share: the player is alive, not busy, done
with the last spell, and has the spellbook, level, runes and items. The
effect checks its target, and only then uses anything up.

- **Nothing is made or lost by accident.** What a spell takes and what it
  gives change hands in one step or not at all (`Inventory#transact`). A
  nature rune cannot pay for the spell that turns it into gold, and a full
  inventory or too many coins refuses the spell instead of losing its result.
- **Alchemy** gives 40% or 60% of an item's value, one item a cast. Coins and
  items that cannot be traded are refused.
- **Superheat Item** makes steel of iron ore when there are 2 coal and the
  level for it, iron otherwise, and gives Smithing experience (more for gold
  with goldsmith gauntlets).
- **Telekinetic Grab** needs the item in sight and within 10 tiles, so it
  works over a fence or a counter. The item is taken when the spell reaches
  it, by whoever gets to it first; the runes are spent either way.
- **Orbs** go on being charged until the orbs or the runes run out.
- **Teleother** asks its target, whose answer counts only whilst the window
  asking is open. A player who is busy, or could not teleport, is not asked.

### Teleporting

Anything can teleport a player the way the spells do, tablets, jewellery and
minigames included:

```ruby
Magic::Teleports.teleport(player, Position.new(3222, 3218))          # looks modern
Magic::Teleports.teleport(player, position, Magic::Teleports::ANCIENT)
Magic::Teleports.teleport(player, position) { take_a_charge(player) } # what it costs
```

A player who may not teleport is told why. One going into the Wilderness from
outside is warned first, and may stay (see the areas plugin): so take what a
teleport costs in the block, which is called only as it starts, and which
stops it by returning `false`. Everything that stops a teleport is checked
again by then. They are held
still and busy for 4 ticks, then land up to two steps from the spot, never
through a wall. They can be hit meanwhile, and dying ends it. Landing breaks
a freeze.

What stops one: being above level 20 in the Wilderness, an area's
`no_teleport`, and any check a plugin adds with `Teleports.refuse`. The
combat plugin's is Tele Block. `Teleports.arrived` runs a block on landing.
`::home` (the cmd-teleport plugin) is a teleport like any other, with one more
limit of its own: not for 10 seconds after a fight.

## Runes

A player has as many runes of a kind as they carry, plus every combination
rune that holds it (steam, mist, dust, smoke, mud, lava), or an endless
supply if they wield a staff of its element. Elemental staffs, battlestaffs
and mystic staffs count, as do the lava staffs (earth and fire) and mud
staffs (water and earth). This is the client's count, read from the cache.

Casting uses the runes up: none of an element a staff gives, then plain
runes, then combination runes, those that count for two kinds still needed
first. The inventory counts and takes them in Java (`Inventory#getAmount`
and `Inventory#take`), a call for each kind of rune.

## What casting needs

`Magic.refusal(player, spell)` gives the reason a player cannot cast a spell
now, or nil:

- "You can't cast that spell from this spellbook."
- "You need a Magic level of 41 to cast this spell." (current levels, as the
  client checks them; a lowered Magic level can put a spell out of reach)
- "You need to be wielding Iban's staff to cast this spell."
- "You do not have enough Fire runes to cast this spell."

## Spellbooks

Every player starts with the modern book. Praying at the Ancient altar in
the Jaldraocht Pyramid ("A mysterious ancient altar to some forgotten
god...") opens Ancient Magicks, "You feel a strange wisdom fill your
mind...", and praying again goes back, "You feel a strange drain upon your
memory...". There are no quests yet, so Desert Treasure is not needed.
Admins can switch with `::spellbook`.

The book is saved with the player, as `magic.spellbook` (absent for the
modern book). Switching books forgets the spell chosen to autocast.

## API

- `Magic::Spells.for_button(id)`, `.for_autocast_button(id)`, `.find(key)`,
  `ALL` and `CHARGE`.
- `Magic.refusal(player, spell)`, `Magic.level_refusal(player, spell)` and
  `Magic.use_runes(player, spell)`.
- `Magic::Runes.count(player, rune)`, `.missing(player, runes)` and
  `.use(player, runes)`.
- `Magic::Spellbooks.book(player)` and `.switch(player, book)`.

- `Magic::Utility.find(key)`, `.cast(player, spell, *target)` and
  `.effect(name) { ... }`.
- `Magic::Teleports.teleport(player, position, style) { cost }`,
  `.refusal(player)`, `.refuse { ... }` and `.arrived { ... }`.
- `Magic::CastFromAfar`: an action that walks up to something and casts.

## Testing

`test/org/apollo/plugins/TestMagic` checks every spell and every autocast
button against the client's cache. It tests counting and using up runes,
what casting needs, and real fights: casting on a click and on arrival, when
hits land, the impact graphic's timing, splashes, Protect from Magic, max
hits, magic defence, freezing, curses, Tele Block, the Ancient spells'
effects, autocasting and its menus, a spell cast while autocasting, and the
Ancient altar. `TestUtilitySpells` tests the spells not cast in a fight, most
of all what must not be doubled or lost. `TestPlacesOnTheMap` checks that
every teleport lands on open ground in the cache's map, and `TestClientIds`
every spell's animation and graphics, and the items they take and make.

## Limits

- Watchtower and Ape Atoll Teleport land on the ground, not on the upper
  floors the game uses: ladders do not work yet, so nobody could get down.
- Teleports need no quests first, and Bones to Peaches no Mage Training
  Arena. Enchanted jewellery has its name but not its powers.
- Bones to Bananas and Peaches turn ordinary bones only.
- Combination runes always count, as the client counts them in a members
  world (its default).
- God spells need no casts in the Mage Arena first, and Iban Blast and
  Magic Dart need no quests.
