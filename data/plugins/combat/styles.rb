# Attack styles: the kind of each option on the combat tab. Each gives
# invisible level boosts and decides which skills the damage trains.
#
# The tab's buttons are stances (weapons.rb): "Slash (Aggressive)" is a stance
# whose attack type is slash and whose attack style is aggressive.
#
# The boosts are to the levels the combat style uses: for melee, Attack for
# accuracy and Strength for damage; for ranged, Ranged for both (so the
# ranged Accurate style boosts both by 3). Defence boosts apply to whoever
# holds the style, whatever attacks them.
#
# speed_bonus makes attacks that many ticks faster, and range_bonus adds
# tiles to a ranged weapon's range. experience_rate is the experience per
# point of damage, shared between the trained skills.
#
# Spells are cast in the 'magic' style: no boosts, and Magic trained at
# half the rate of the other skills (a spell gives experience of its own
# for being cast).
#
# To add a style, add an AttackStyle to ALL. Styles are looked up by name (a
# string).

require 'java'
java_import 'org.apollo.game.model.Skill'

module Combat
  AttackStyle = Data.define(:name, :attack_boost, :strength_boost, :defence_boost, :trained_skills,
                            :speed_bonus, :range_bonus, :experience_rate) do
    def self.of(name:, trained_skills:, attack_boost: 0, strength_boost: 0, defence_boost: 0, speed_bonus: 0,
                range_bonus: 0, experience_rate: EXPERIENCE_PER_DAMAGE)
      new(name:, attack_boost:, strength_boost:, defence_boost:, trained_skills: trained_skills.freeze,
          speed_bonus:, range_bonus:, experience_rate:)
    end
  end

  module Styles
    ALL = [
      AttackStyle.of(name: 'accurate', attack_boost: 3, trained_skills: [Skill::ATTACK]),
      AttackStyle.of(name: 'aggressive', strength_boost: 3, trained_skills: [Skill::STRENGTH]),
      AttackStyle.of(name: 'defensive', defence_boost: 3, trained_skills: [Skill::DEFENCE]),
      AttackStyle.of(name: 'controlled', attack_boost: 1, strength_boost: 1, defence_boost: 1,
                     trained_skills: [Skill::ATTACK, Skill::STRENGTH, Skill::DEFENCE]),
      # the ranged tabs: bow, crossbow and thrown
      AttackStyle.of(name: 'ranged accurate', attack_boost: 3, strength_boost: 3, trained_skills: [Skill::RANGED]),
      AttackStyle.of(name: 'rapid', speed_bonus: 1, trained_skills: [Skill::RANGED]),
      AttackStyle.of(name: 'longrange', defence_boost: 3, range_bonus: 2, trained_skills: [Skill::RANGED, Skill::DEFENCE]),
      # spells, cast from the spellbook or autocast
      AttackStyle.of(name: 'magic', trained_skills: [Skill::MAGIC], experience_rate: MAGIC_EXPERIENCE_PER_DAMAGE),
    ].to_h { |style| [style.name, style] }.freeze

    module_function

    def names
      ALL.keys
    end

    # The style with a name, or nil.
    def find(name)
      ALL[name]
    end
  end
end
