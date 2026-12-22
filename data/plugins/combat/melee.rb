# The melee combat style: fighting from a tile next to the target.
#
# A combat style is a module the CombatAction (combat.rb) asks:
#
#   NAME                                          -> :melee, :ranged, :magic
#                                                    (what protection
#                                                    prayers see)
#   in_reach?(attacker, from, to)                 -> can an attack land from
#                                                    here?
#   approach(attacker, target_position)           -> move closer for a tick;
#                                                    false if it never can
#   refusal(attacker, victim)                     -> why it cannot attack at
#                                                    all (no ammo, no runes),
#                                                    or nil
#   shots(attacker, wanted)                       -> how many hits it can
#                                                    make (ammo permitting)
#   roll(attacker, victim, stance, special)       -> the damage of one hit
#   max_hit(character)                            -> its normal max hit
#   launch(attacker, victim, from, to, special, shots)
#                                                 -> fire them (ammo,
#                                                    graphics, projectiles);
#                                                    returns the ticks until
#                                                    they land, 0 for now
#
# Ranged (ranged.rb) is another. Magic (magic.rb) answers the first four and
# max_hit, but casts a spell in place of the rest (Magic.cast): no specials,
# runes, and a spell can splash or do more than damage.

# Reach uses the map's collision (org.apollo.game.model.region): a melee
# attack needs no wall between the two tiles. Chasing is chase.rb's.

require 'java'
java_import 'org.apollo.game.model.Skill'

module Combat
  module Melee
    NAME = :melee

    module_function

    # Melee reaches the four tiles next to the target, not the diagonals, and
    # not through a wall: the client's test for reaching a 1 by 1 object.
    def in_reach?(_attacker, from, to)
      return false unless from.height == to.height and (from.x - to.x).abs + (from.y - to.y).abs == 1

      World.world.collision_map.reached_object(from.x, from.y, from.height, to.x, to.y, 1, 1, 0)
    end

    def approach(attacker, target_position)
      Chase.towards(attacker, target_position)
    end

    def refusal(_attacker, _victim = nil)
      nil
    end

    def shots(_attacker, wanted)
      wanted
    end

    # A melee hit lands at once.
    def launch(_attacker, _victim, _from, _to, _special, _shots)
      0
    end

    # Rolls one hit with a stance, and a special attack's multipliers if one
    # is given (see Special in specials.rb).
    def roll(attacker, victim, stance, special = nil, random = Random)
      highest = (max_hit(attacker, stance) * (special ? special.damage : 1.0)).floor
      Combat.roll_hit(attack_roll(attacker, stance, special), Combat.defence_roll(victim, stance.attack_type),
                      highest, special, random)
    end

    # How well an attack with a stance (and a special) aims.
    def attack_roll(attacker, stance, special = nil)
      roll = Formulas.attack_roll(Combat.level(attacker, Skill::ATTACK), stance.style.attack_boost,
                                  Equipment.bonuses_for(attacker).attack(stance.attack_type))
      (roll * (special ? special.accuracy : 1.0)).floor
    end

    # The highest damage a character's normal melee hits can deal with a
    # stance (by default, its current one).
    def max_hit(character, stance = Weapons.stance_for(character))
      Formulas.max_hit(Combat.level(character, Skill::STRENGTH), stance.style.strength_boost,
                       Equipment.bonuses_for(character).strength)
    end
  end
end
