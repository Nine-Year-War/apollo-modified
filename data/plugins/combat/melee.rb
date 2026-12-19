# The melee combat style: fighting from a tile next to the target.
#
# A combat style answers three questions for the CombatAction (combat.rb):
#
#   in_reach?(from, to)                        -> can an attack land from here?
#   approach(attacker, target_position)        -> move closer for a tick
#   roll(attacker, victim, stance, special)    -> the damage of one hit
#
# Ranged and magic (1.0.5) are further modules answering the same.

require 'java'
java_import 'org.apollo.game.model.Position'
java_import 'org.apollo.game.model.Skill'

module Combat
  module Melee
    module_function

    # Melee reaches the four tiles next to the target, not the diagonals.
    def in_reach?(from, to)
      from.height == to.height and (from.x - to.x).abs + (from.y - to.y).abs == 1
    end

    # Takes one step towards the nearest tile next to the target. There is no
    # collision data yet, so the path is a straight line.
    def approach(attacker, target_position)
      x, y, height = target_position.x, target_position.y, target_position.height
      neighbours = [[x - 1, y], [x + 1, y], [x, y - 1], [x, y + 1]]
      here = attacker.position
      dx, dy = neighbours.min_by { |nx, ny| [(nx - here.x).abs + (ny - here.y).abs, nx, ny] }

      queue = attacker.walking_queue
      queue.clear
      queue.add_step Position.new(dx, dy, height)
    end

    # Rolls one hit with a stance, and a special attack's multipliers if one
    # is given (see Special in specials.rb).
    def roll(attacker, victim, stance, special = nil, random = Random)
      highest = (max_hit(attacker, stance) * (special ? special.damage : 1.0)).floor
      if special&.outcome == :all_or_nothing
        return Formulas.roll_all_or_nothing(ALL_OR_NOTHING_CHANCE, highest, random)
      end

      chance = Formulas.hit_chance(attack_roll(attacker, stance, special), defence_roll(victim, stance),
                                   special ? special.accuracy_rolls : 1)
      Formulas.roll_damage(chance, highest, random)
    end

    # How well an attack with a stance (and a special) aims.
    def attack_roll(attacker, stance, special = nil)
      roll = Formulas.attack_roll(level(attacker, Skill::ATTACK), stance.style.attack_boost,
                                  Equipment.bonuses_for(attacker).attack(stance.attack_type))
      (roll * (special ? special.accuracy : 1.0)).floor
    end

    # How well a victim defends against an attack with a stance.
    def defence_roll(victim, stance)
      Formulas.defence_roll(level(victim, Skill::DEFENCE), Weapons.stance_for(victim).style.defence_boost,
                            Equipment.bonuses_for(victim).defence(stance.attack_type))
    end

    # The highest damage a character's normal melee hits can deal with a
    # stance (by default, its current one).
    def max_hit(character, stance = Weapons.stance_for(character))
      Formulas.max_hit(level(character, Skill::STRENGTH), stance.style.strength_boost,
                       Equipment.bonuses_for(character).strength)
    end

    def level(character, skill)
      character.skill_set.get_skill(skill).current_level
    end
  end
end
