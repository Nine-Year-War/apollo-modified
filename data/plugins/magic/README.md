# Magic plugin

The Magic skill: runes, combination runes and elemental staffs, the modern
and Ancient spellbooks with every combat spell in them, what casting a spell
needs, and switching spellbooks at the Ancient altar. Current as of
apollo-mod 1.0.5U.

Casting spells in a fight, autocasting and what spells do when they hit
belong to the combat plugin (`combat/magic.rb` and `combat/autocast.rb`),
which depends on this one. This plugin depends on the prayer plugin, whose
altar code walks a player to the Ancient altar.

## Files

| File | Contents |
|---|---|
| `runes.rb` | Rune ids and names, combination runes, the staffs that give runes; counting and using up runes |
| `spells.rb` | Every combat spell of both books, and Charge: levels, runes, staffs, animations, graphics, max hits, experience, effects, autocast buttons |
| `spellbooks.rb` | The player's spellbook (saved), shown on the magic tab at login, and switching it |
| `casting.rb` | What casting needs (`Magic.refusal`), and using the runes up |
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

The teleports, alchemy, enchanting and other spells that are not cast in a
fight are not here yet.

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

## Testing

`test/org/apollo/plugins/TestMagic` checks every spell and every autocast
button against the client's cache. It tests counting and using up runes,
what casting needs, and real fights: casting on a click and on arrival, when
hits land, the impact graphic's timing, splashes, Protect from Magic, max
hits, magic defence, freezing, curses, Tele Block, the Ancient spells'
effects, autocasting and its menus, a spell cast while autocasting, and the
Ancient altar. `TestClientIds` checks every spell's animation and graphics.

## Limits

- Bursts and barrages hit only their target: combat is single-way.
- Smoke spells do not poison: there is no poison yet.
- Combination runes always count, as the client counts them in a members
  world (its default).
- God spells need no casts in the Mage Arena first, and Iban Blast and
  Magic Dart need no quests.
