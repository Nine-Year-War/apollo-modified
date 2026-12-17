# Melee accuracy and damage formulas. Pure functions with no Java
# dependencies, so they can be unit tested on their own.
#
# They follow the well-known RuneScape melee model: an attack roll against a
# defence roll decides whether a hit lands, and a landed hit deals 0 to the
# maximum hit, uniformly.

module Combat
  module Formulas
    # Invisible level boosts from the attack style: [attack, strength, defence].
    # Styles are plain strings: they are stored in player attributes, and
    # keeping them as strings avoids creating symbols at runtime.
    STYLE_BONUSES = {
      'accurate'   => [3, 0, 0].freeze,
      'aggressive' => [0, 3, 0].freeze,
      'defensive'  => [0, 0, 3].freeze,
      'controlled' => [1, 1, 1].freeze,
    }.freeze

    DEFAULT_STYLE = 'accurate'

    STYLES = STYLE_BONUSES.keys.freeze

    module_function

    def effective_level(level, style_bonus)
      level + style_bonus + 8
    end

    # The attacker's roll: higher is more accurate.
    def attack_roll(attack_level, style_bonus, attack_bonus)
      effective_level(attack_level, style_bonus) * (attack_bonus + 64)
    end

    # The defender's roll against an attack.
    def defence_roll(defence_level, style_bonus, defence_bonus)
      effective_level(defence_level, style_bonus) * (defence_bonus + 64)
    end

    # The chance, from 0 to 1, that an attack lands.
    def hit_chance(attack_roll, defence_roll)
      if attack_roll > defence_roll
        1.0 - (defence_roll + 2.0) / (2.0 * (attack_roll + 1))
      else
        attack_roll / (2.0 * (defence_roll + 1))
      end
    end

    # The highest damage a hit can deal.
    def max_hit(strength_level, style_bonus, strength_bonus)
      (effective_level(strength_level, style_bonus) * (strength_bonus + 64) + 320) / 640
    end

    # Rolls the damage of one attack.
    def roll_damage(chance, max_hit, random = Random)
      random.rand < chance ? random.rand(0..max_hit) : 0
    end
  end
end
