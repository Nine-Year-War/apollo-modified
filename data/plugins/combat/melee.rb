# The melee combat style: fighting from a tile next to the target.
#
# A combat style answers three questions for the CombatAction (combat.rb):
#
#   in_reach?(from, to)                        -> can an attack land from here?
#   approach(attacker, target_position)        -> move closer for a tick
#   roll(attacker, victim, stance, special)    -> the damage of one hit
#
# Ranged and magic (1.0.5) are further modules answering the same.
#
# Reach and paths use the map's collision (org.apollo.game.model.region), so
# a melee attack needs no wall between the two tiles, and chasing walks the
# path the client itself would walk to the target.

require 'java'
java_import 'org.apollo.game.model.Direction'
java_import 'org.apollo.game.model.Position'
java_import 'org.apollo.game.model.Skill'

module Combat
  module Melee
    module_function

    # The directions tried, in order, to step off a target's tile, and the
    # step each takes.
    STEP_OFF = { Direction::WEST => [-1, 0], Direction::EAST => [1, 0], Direction::SOUTH => [0, -1],
                 Direction::NORTH => [0, 1] }.freeze

    # Melee reaches the four tiles next to the target, not the diagonals, and
    # not through a wall: the client's test for reaching a 1 by 1 object.
    def in_reach?(from, to)
      return false unless from.height == to.height and (from.x - to.x).abs + (from.y - to.y).abs == 1

      World.world.collision_map.reached_object(from.x, from.y, from.height, to.x, to.y, 1, 1, 0)
    end

    # Walks towards the target: the path the client walks to a player it
    # interacts with, to a side of the target's tile. The path is only
    # searched again when the target has moved or the last path has been
    # walked, so a chase costs a search now and then, not every tick (and an
    # unreachable target is not searched for again until it moves).
    def approach(attacker, target_position)
      queue = attacker.walking_queue
      here = attacker.position
      chase = State.get(attacker, State::CHASE)
      return if chase == target_position and (queue.size.positive? or State.get(attacker, State::CHASE_FAILED))

      State.set(attacker, State::CHASE, target_position)
      queue.clear
      if here == target_position
        step_off(attacker)
        return
      end

      path = World.world.path_finder.find_object(here, target_position.x, target_position.y, 1, 1, 0)
      State.set(attacker, State::CHASE_FAILED, path.nil?)
      if path.nil?
        attacker.send_message CANT_REACH
      else
        path.each { |waypoint| queue.add_step waypoint }
      end
    end

    CANT_REACH = "I can't reach that!"

    # Steps off the target's tile, to the first open side.
    def step_off(attacker)
      here = attacker.position
      direction, (dx, dy) = STEP_OFF.find { |candidate, _| World.world.collision_map.traversable(here, candidate) }
      return if direction.nil?

      attacker.walking_queue.add_step Position.new(here.x + dx, here.y + dy, here.height)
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
