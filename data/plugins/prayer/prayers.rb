# The prayer book: every prayer on the prayer tab (interface 5608) and what
# it does.
#
# These are the eighteen prayers of the client's (377) cache, with its
# button and config ids. Clicking a prayer's button flips its config in the
# client at once (lighting it); the server then switches the prayer on or
# off, or puts the config back if it may not (see prayer.rb).
#
# A prayer has:
#
#   level    - the Prayer level it needs (the base level, not the points)
#   drain    - its drain rate: how fast it uses points (see prayer.rb)
#   group    - prayers of the same group cannot be on together: switching
#              one on switches the others off
#   boosts   - multipliers of the skills it raises in combat
#   protects - the combat style its protection is against (:melee,
#              :ranged, :magic), or nil
#   icon     - the icon it puts over the player's head (see
#              org.apollo.game.model.Player#getPrayerIcon), or nil
#
# The overhead prayers (protection, Retribution, Redemption and Smite) are
# one group: a player shows one icon at a time. What Retribution, Redemption
# and Smite do is in prayer.rb.
#
# Drain rates are the game's: Thick Skin (1) uses a point every 36 seconds
# with no prayer bonus, the protection prayers (12) one every 3 seconds,
# Smite (18) one every 2.

require 'java'
java_import 'org.apollo.game.model.Skill'

module Prayer
  Definition = Data.define(:index, :key, :name, :level, :button, :config, :drain, :group, :boosts, :protects,
                           :icon) do
    # The bit of this prayer in a player's set of active prayers.
    def bit
      1 << index
    end
  end

  BOOK = [
    [:thick_skin, 'Thick Skin', 1, 5609, 83, 1, :defence, { Skill::DEFENCE => 1.05 }],
    [:burst_of_strength, 'Burst of Strength', 4, 5610, 84, 1, :strength, { Skill::STRENGTH => 1.05 }],
    [:clarity_of_thought, 'Clarity of Thought', 7, 5611, 85, 1, :attack, { Skill::ATTACK => 1.05 }],
    [:rock_skin, 'Rock Skin', 10, 5612, 86, 6, :defence, { Skill::DEFENCE => 1.1 }],
    [:superhuman_strength, 'Superhuman Strength', 13, 5613, 87, 6, :strength, { Skill::STRENGTH => 1.1 }],
    [:improved_reflexes, 'Improved Reflexes', 16, 5614, 88, 6, :attack, { Skill::ATTACK => 1.1 }],
    [:rapid_restore, 'Rapid Restore', 19, 5615, 89, 1, nil, {}],
    [:rapid_heal, 'Rapid Heal', 22, 5616, 90, 2, nil, {}],
    [:protect_item, 'Protect Item', 25, 5617, 91, 2, nil, {}],
    [:steel_skin, 'Steel Skin', 28, 5618, 92, 12, :defence, { Skill::DEFENCE => 1.15 }],
    [:ultimate_strength, 'Ultimate Strength', 31, 5619, 93, 12, :strength, { Skill::STRENGTH => 1.15 }],
    [:incredible_reflexes, 'Incredible Reflexes', 34, 5620, 94, 12, :attack, { Skill::ATTACK => 1.15 }],
    [:protect_from_magic, 'Protect from Magic', 37, 5621, 95, 12, :overhead, {}, :magic, 2],
    [:protect_from_missiles, 'Protect from Missiles', 40, 5622, 96, 12, :overhead, {}, :ranged, 1],
    [:protect_from_melee, 'Protect from Melee', 43, 5623, 97, 12, :overhead, {}, :melee, 0],
    [:retribution, 'Retribution', 46, 683, 98, 3, :overhead, {}, nil, 3],
    [:redemption, 'Redemption', 49, 684, 99, 6, :overhead, {}, nil, 5],
    [:smite, 'Smite', 52, 685, 100, 18, :overhead, {}, nil, 4],
  ].each_with_index.map do |(key, name, level, button, config, drain, group, boosts, protects, icon), index|
    Definition.new(index:, key:, name:, level:, button:, config:, drain:, group:, boosts: boosts.freeze,
                   protects:, icon:)
  end.freeze

  BY_KEY = BOOK.to_h { |prayer| [prayer.key, prayer] }.freeze
  BY_BUTTON = BOOK.to_h { |prayer| [prayer.button, prayer] }.freeze

  # The bits of every prayer that boosts or protects, by what it does, so the
  # combat formulas can tell at a glance whether any prayer matters.
  BOOSTING = BOOK.select { |prayer| prayer.boosts.any? }.sum(&:bit)
  PROTECTING = BOOK.select(&:protects).sum(&:bit)
end
