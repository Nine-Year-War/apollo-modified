# Changelog

Versions are suffixed S (started), U (unfinished) or F (finished).

## apollo-mod 1.0.3F — review and cleanup

A review of everything changed since the original Apollo, for unintended
differences in threading, performance or gameplay, and a cleanup of the combat
plugin ahead of 1.0.4 and 1.0.5.

### Threading and performance

- Logging in no longer blocks a network thread. Registering a player waits
  for the game lock, which is held for the whole pulse; since the Netty 4
  update that wait happened on a Netty event loop, stalling every connection
  on it while a pulse ran. It happens on the login worker again, as in the
  original Apollo. See `docs/threading.md`.
- The Ruby plugin runtime is back to JRuby's default (singleton) scope, as in
  the original Apollo.
- Audited every other change against the original; the results are in
  `docs/threading.md`. No other change alters the pulse, its order or the
  threads that touch game state.

### Combat plugin

- Split into files by responsibility: `state.rb`, `styles.rb`, `rules.rb` and
  `melee.rb` are new; see `data/plugins/combat/README.md`.
- Attack styles are one record each (boosts and trained skills together),
  where they were split between two files.
- Items have a full bonus vector (stab, slash, crush, magic, ranged, the five
  defences, strength and more), from a swappable source, so real item data can
  replace the name-based estimates without touching the rest.
- Weapons have an attack type, and attacks are checked against the matching
  defence.
- Melee is a combat style module behind a small interface, which ranged and
  magic can implement.
- Hit resolution (damage, block animation, experience, retaliation, death) is
  shared by every combat style.
- Gameplay is unchanged: the same rolls, timings, rules and messages.
- Attack styles are keyed by string, not symbol. Under sustained load, a
  `fetch(:accurate)` on a hash containing `:accurate` intermittently failed
  (with the JIT on or off); creating the symbol at run time was the common
  factor, and the failures stopped once it was removed.

### Naming and versioning

- `SetPlayerActionEvent` calls its 1–5 value `option`, like
  `PlayerActionEvent`; the combat constant is `Combat::ATTACK_OPTION`.
- The build is `apollo-mod` 1.0.3F: the server logs its version at start-up,
  and the archive is `apollo-mod-1.0.3F-dist.tar.gz`.

## Roadmap

- **1.0.4:** complete melee: combat-tab interfaces, special attacks, correct
  equipment bonuses.
- **1.0.5:** ranged combat and all magic spells.
