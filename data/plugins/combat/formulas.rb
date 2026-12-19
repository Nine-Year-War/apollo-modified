# Accuracy and damage formulas. Pure functions with no game or Java
# dependencies, so they can be unit tested on their own.
#
# They follow the well-known RuneScape model: an attack roll against a defence
# roll decides whether a hit lands, and a landed hit deals 0 to the maximum
# hit, uniformly. Boosts come from the attack style, bonuses from equipment.

module Combat
  module Formulas
    module_function

    def effective_level(level, boost)
      level + boost + 8
    end

    # The attacker's roll: higher is more accurate.
    def attack_roll(attack_level, boost, attack_bonus)
      effective_level(attack_level, boost) * (attack_bonus + 64)
    end

    # The defender's roll against an attack.
    def defence_roll(defence_level, boost, defence_bonus)
      effective_level(defence_level, boost) * (defence_bonus + 64)
    end

    # The chance, from 0 to 1, that an attack lands: that a random number up
    # to the attack roll beats one up to the defence roll.
    #
    # With rolls > 1 the attacker rolls that many times against the one
    # defence roll and keeps the highest (the dragon scimitar's special).
    # Treating the rolls as continuous, a best of n misses with chance
    # D^n / ((n + 1) * A^n) when A >= D, and lands with chance
    # n * A / ((n + 1) * D) when A < D; for n = 1 that is the usual formula.
    def hit_chance(attack_roll, defence_roll, rolls = 1)
      return single_hit_chance(attack_roll, defence_roll) if rolls <= 1

      attack, defence, n = attack_roll.to_f, defence_roll.to_f, rolls
      return 1.0 if defence <= 0
      return 0.0 if attack <= 0

      if attack >= defence
        1.0 - (defence / attack)**n / (n + 1)
      else
        n * attack / ((n + 1) * defence)
      end
    end

    def single_hit_chance(attack_roll, defence_roll)
      if attack_roll > defence_roll
        1.0 - (defence_roll + 2.0) / (2.0 * (attack_roll + 1))
      else
        attack_roll / (2.0 * (defence_roll + 1))
      end
    end

    # The highest damage a hit can deal.
    def max_hit(strength_level, boost, strength_bonus)
      (effective_level(strength_level, boost) * (strength_bonus + 64) + 320) / 640
    end

    # Rolls the damage of one attack.
    def roll_damage(chance, max_hit, random = Random)
      random.rand < chance ? random.rand(0..max_hit) : 0
    end

    # Rolls an all-or-nothing attack: the maximum hit with a chance, else 0,
    # whatever the accuracy (the abyssal whip's special).
    def roll_all_or_nothing(chance, max_hit, random = Random)
      random.rand < chance ? max_hit : 0
    end
  end
end
