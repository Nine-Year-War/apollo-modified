# Prayer plugin

The Prayer skill: the prayer book, burying bones and praying at altars. The
combat plugin depends on it for what prayers do in a fight, and the magic
plugin for the Ancient altar.

## Files

| File | Contents |
|---|---|
| `prayers.rb` | The prayer book: each prayer's level, button, config, drain rate, group, boosts, protection and head icon |
| `prayer.rb` | Switching prayers on and off, the drain, head icons, and what prayers do in a fight (the API combat uses) |
| `bones.rb` | The "Bury" option on bones, for experience |
| `altars.rb` | "Pray-at" on any altar refills Prayer points, unless another plugin says what praying at it does |

## The prayer book

The eighteen prayers of the prayer tab (interface 5608), Thick Skin to Smite,
on buttons 5609 to 5623 and 683 to 685, lit by configs 83 to 100. The client
lights or dims a prayer itself when its button is clicked; the server then
switches it on or off, or dims it again if it may not be used (too low a
level, no points, dying). It answers every click with the prayer's config, also
when it agrees: if a click is lost, or goes wrong, the client is put back to
what it was last sent. Prayers of a group replace each other: the three
Defence, Strength and Attack tiers, and the overhead prayers (protection,
Retribution, Redemption, Smite).

Points are the current Prayer level; the level a prayer needs is the base
level. Prayers are not saved: a player logs in with none on.

## Drain

The game's: every tick a player prays, their drain counter grows by the
drain rates of their active prayers (Thick Skin 1, Rock Skin 6, Steel Skin
and the protection prayers 12, Smite 18...), and each time it passes their
drain resistance (60, plus 2 per point of prayer bonus) a point goes. So
Thick Skin uses a point every 36 seconds and a protection prayer one every 3,
with no prayer bonus. Switching a prayer on and off within a tick costs
nothing. At 0 points every prayer goes out.

One task drains every praying player; players not praying cost nothing. Each
player's drain is guarded, so one that fails is logged and the rest go on, and
so is the task as a whole (the scheduler would otherwise stop it for everyone).

## In a fight

- **Boosts**: the Attack, Strength and Defence prayers multiply the levels the
  combat formulas use (5%, 10%, 15%).
- **Protection**: against another player, a protection prayer lets 60% of a
  hit of its combat style through. It counts when the attack is made.
- **Head icons**: every overhead prayer shows its icon over the player's
  head (`Player#setPrayerIcon`): the protection prayers on the 317 head icon
  bits 3 to 5, Retribution, Smite and Redemption on bits 6, 1 and 2, which
  the client's player icon table holds (a skull, bit 0, can show with
  any).
- **Smite** drains a quarter of the damage its player deals from the
  victim's points.
- **Redemption**, when a hit (not a 0) leaves its player alive under a tenth
  of their Hitpoints, heals a quarter of their Prayer level and uses every
  point.
- **Retribution**, when its player dies, hits the killer, if next to them,
  for up to a quarter of their Prayer level. In multi-way combat it hits
  everyone next to them.
- **Rapid Restore** and **Rapid Heal** double how fast drained stats and
  Hitpoints come back. The engine does the healing
  (`SkillNormalizationTask`); these tell it which skills recover rapidly
  (`SkillSet#setRapidRecovery`).
- **Protect Item** keeps its player one more item when they die, with a skull
  or without, if it is on when the killing blow lands (the combat plugin's
  `drops.rb`). Smite can put it out first.
- Every prayer goes out on death.

## Burying and altars

Burying takes the bones, plays the kneeling animation and gives the
experience at once (4.5 for bones up to 140 for ourg bones); the next bones
can be buried two ticks later.

Any object whose first option is "Pray-at" is an altar. The client walks the
player there; when they stand where the altar can be used from (the client's
own test), their points are refilled.

Some altars do something else. Another plugin says what with
`Prayer::Altars.use(object_id) { |player, altar| ... }`, and praying at that
altar calls the block instead, once the player has reached it. The magic
plugin makes the Ancient altar (6552) switch spellbooks this way.

## API

`Prayer.active?(character, key)`, `Prayer.multiplier(character, skill)`,
`Prayer.protection(character)`, `Prayer.reduce_damage(victim,
combat_style, damage)`, `Prayer.on_hit(attacker, victim, dealt)`,
`Prayer.retribution(victim)`, `Prayer.deactivate_all(character)`,
`Prayer.points(player)`, `Prayer.set_points(player, points)`,
`Prayer.run_out(player)` and `Prayer::Altars.use(object_id, &block)`.

The prayer bonus comes from the combat plugin's equipment bonuses when that
plugin is loaded, and is 0 otherwise.

## Testing

`test/org/apollo/plugins/TestPrayer` tests the book, switching, drain and
the prayer bonus, boosts, protection, head icons, Smite, Redemption,
Retribution, rapid recovery, death and burying; `TestClientIds` checks the
book against the prayer tab in the cache.
