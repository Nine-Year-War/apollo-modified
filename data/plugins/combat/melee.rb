# The melee combat style: fighting from a tile next to the target.
#
# A combat style answers three questions for the CombatAction (combat.rb):
#
#   in_reach?(from, to)                       -> can an attack land from here?
#   approach(attacker, target_position)       -> move closer for a tick
#   roll(attacker, victim, weapon, style)     -> the damage of one attack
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

    def roll(attacker, victim, weapon, style)
      attacker_bonuses = Equipment.bonuses_for(attacker)
      victim_bonuses = Equipment.bonuses_for(victim)
      type = weapon.attack_type

      attack_roll = Formulas.attack_roll(level(attacker, Skill::ATTACK), style.attack_boost,
                                         attacker_bonuses.attack(type))
      defence_roll = Formulas.defence_roll(level(victim, Skill::DEFENCE), Styles.of(victim).defence_boost,
                                           victim_bonuses.defence(type))
      max_hit = Formulas.max_hit(level(attacker, Skill::STRENGTH), style.strength_boost, attacker_bonuses.strength)

      Formulas.roll_damage(Formulas.hit_chance(attack_roll, defence_roll), max_hit)
    end

    # The highest damage a character's melee attacks can deal right now.
    def max_hit(character)
      Formulas.max_hit(level(character, Skill::STRENGTH), Styles.of(character).strength_boost,
                       Equipment.bonuses_for(character).strength)
    end

    def level(character, skill)
      character.skill_set.get_skill(skill).current_level
    end
  end
end
