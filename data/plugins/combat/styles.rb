# Attack styles: what a player chooses on the combat tab. Each gives invisible
# level boosts and decides which skills the damage trains.
#
# To add a style, add an AttackStyle to ALL. Styles are looked up by name (a
# string) and stored by name in the player's attributes.

require 'java'
java_import 'org.apollo.game.model.Skill'

module Combat
  AttackStyle = Data.define(:name, :attack_boost, :strength_boost, :defence_boost, :trained_skills)

  module Styles
    ALL = [
      AttackStyle.new(name: 'accurate',   attack_boost: 3, strength_boost: 0, defence_boost: 0,
                      trained_skills: [Skill::ATTACK].freeze),
      AttackStyle.new(name: 'aggressive', attack_boost: 0, strength_boost: 3, defence_boost: 0,
                      trained_skills: [Skill::STRENGTH].freeze),
      AttackStyle.new(name: 'defensive',  attack_boost: 0, strength_boost: 0, defence_boost: 3,
                      trained_skills: [Skill::DEFENCE].freeze),
      AttackStyle.new(name: 'controlled', attack_boost: 1, strength_boost: 1, defence_boost: 1,
                      trained_skills: [Skill::ATTACK, Skill::STRENGTH, Skill::DEFENCE].freeze),
    ].to_h { |style| [style.name, style] }.freeze

    DEFAULT = ALL.fetch('accurate')

    module_function

    def names
      ALL.keys
    end

    # The style with a name, or nil.
    def find(name)
      ALL[name]
    end

    # A player's chosen style.
    def of(player)
      ALL.fetch(State.get(player, State::STYLE, DEFAULT.name).to_s, DEFAULT)
    end

    def choose(player, style)
      State.set(player, State::STYLE, style.name)
    end
  end
end
