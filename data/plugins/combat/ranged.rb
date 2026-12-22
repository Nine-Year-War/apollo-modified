# The ranged combat style: bows, crossbows and thrown weapons.
#
# It answers the CombatAction as melee does (see melee.rb):
#
# - Reach: the target is within the weapon's range (plus 2 when fighting
#   longrange, up to MAX_RANGE), counted in tiles the long way (a diagonal
#   tile is 1 away), and in the line of sight: nothing that blocks
#   projectiles lies between (CollisionMap#has_line_of_sight). A fence that
#   stops walking does not stop an arrow. A ranger on the target's own tile
#   steps off first, as a melee fighter does.
# - Ammo: bows and crossbows fire what the ammo slot holds, if the weapon
#   takes it (weapons.rb); thrown weapons throw themselves. Each shot uses
#   one up, which lands under the target when the hit does, to be picked
#   up, unless it breaks (AMMO_BREAK_CHANCE). The crystal bow's arrows are
#   its own and vanish.
# - Accuracy uses the Ranged level and the ranged attack bonus against the
#   target's Defence and ranged defence bonus; the max hit uses the Ranged
#   level and the ammo's ranged strength (ammo.rb), with the same formulas
#   as melee.
# - The hit lands when the projectile does: on the first tick after its
#   arrival cycle. A projectile flies at a set speed, so the further the
#   target, the later the hit. The rolls (and the target's protection
#   prayer) are fixed when the shot is fired.

require 'java'
java_import 'org.apollo.game.model.EquipmentConstants'
java_import 'org.apollo.game.model.Graphic'
java_import 'org.apollo.game.model.Item'
java_import 'org.apollo.game.model.Projectile'
java_import 'org.apollo.game.model.Skill'

module Combat
  module Ranged
    NAME = :ranged

    # The furthest any ranged attack reaches, longrange included.
    MAX_RANGE = 10

    # How high the draw graphic plays on the attacker.
    DRAW_HEIGHT = 100

    # Client cycles between the projectiles of an attack that fires several
    # (the magic shortbow's special).
    NEXT_SHOT_DELAY = 10

    # Client cycles in a game tick.
    CYCLES_PER_TICK = 30

    NO_AMMO = 'There is no ammo left in your quiver.'

    module_function

    # Whether a weapon's profile is one ranged combat can fire.
    def supported?(profile)
      case profile.ammo
      when nil then false
      when :thrown then !Ammo.for_id(profile.item_id).nil?
      else true
      end
    end

    # How far a character's ranged attacks reach, with its stance.
    def range(character)
      [Weapons.profile_for(character).range + Weapons.stance_for(character).style.range_bonus, MAX_RANGE].min
    end

    # Distance in tiles, the long way: a diagonal tile is 1 away.
    def distance(from, to)
      [(from.x - to.x).abs, (from.y - to.y).abs].max
    end

    def in_reach?(attacker, from, to)
      return false unless from.height == to.height

      distance = distance(from, to)
      return false if distance.zero? or distance > range(attacker)

      World.world.collision_map.has_line_of_sight(from.x, from.y, from.height, to.x, to.y)
    end

    def approach(attacker, target_position)
      Chase.towards(attacker, target_position)
    end

    # Why a character cannot fire, or nil if it can: no ammo, or ammo its
    # weapon does not take.
    def refusal(attacker, _victim = nil)
      ammo = Weapons.profile_for(attacker).ammo
      return nil unless ammo.is_a?(Set)

      item = attacker.equipment.get(EquipmentConstants::ARROWS)
      return NO_AMMO if item.nil?

      "You can't use that ammo with your #{Weapons.profile_for(attacker).weapon_class.name.downcase}." unless ammo.include?(item.id)
    end

    # The ammo a character fires, or nil.
    def ammo_type(character)
      profile = Weapons.profile_for(character)
      case profile.ammo
      when nil then nil
      when :thrown, :crystal then Ammo.for_id(profile.item_id)
      else Ammo.for_id(character.equipment.get(EquipmentConstants::ARROWS)&.id)
      end
    end

    # The slot ammo is used up from, or nil if it is not used up.
    def ammo_slot(profile)
      case profile.ammo
      when :crystal then nil
      when :thrown then EquipmentConstants::WEAPON
      else EquipmentConstants::ARROWS
      end
    end

    # How many of the shots wanted the ammo allows.
    def shots(attacker, wanted)
      slot = ammo_slot(Weapons.profile_for(attacker))
      return wanted if slot.nil?

      [wanted, attacker.equipment.get(slot)&.amount || 0].min
    end

    def roll(attacker, victim, stance, special = nil, random = Random)
      highest = (max_hit(attacker, stance) * (special ? special.damage : 1.0)).floor
      Combat.roll_hit(attack_roll(attacker, stance, special), Combat.defence_roll(victim, :ranged), highest,
                      special, random)
    end

    # How well a shot with a stance (and a special) aims.
    def attack_roll(attacker, stance, special = nil)
      roll = Formulas.attack_roll(Combat.level(attacker, Skill::RANGED), stance.style.attack_boost,
                                  Equipment.bonuses_for(attacker).ranged)
      (roll * (special ? special.accuracy : 1.0)).floor
    end

    # The highest damage a character's normal shots can deal with a stance
    # (by default, its current one), or 0 with no ammo.
    def max_hit(character, stance = Weapons.stance_for(character))
      ammo = ammo_type(character)
      return 0 if ammo.nil?

      Formulas.max_hit(Combat.level(character, Skill::RANGED), stance.style.strength_boost, ammo.strength)
    end

    # Fires shots: uses up the ammo, plays the draw graphic (a special's own
    # graphic replaces it) and sends the projectiles. Returns the ticks until
    # the last lands.
    def launch(attacker, victim, from, to, special, shots)
      ammo = ammo_type(attacker)
      use_up(attacker, shots)
      attacker.play_graphic Graphic.new(ammo.draw, 0, DRAW_HEIGHT) if ammo.draw and not special&.graphic

      flight = ammo.flight
      graphic = special&.projectile || ammo.projectile
      distance = distance(from, to)
      arrival = 0
      shots.times do |shot|
        delay = flight.delay + shot * NEXT_SHOT_DELAY
        arrival = delay + flight.per_tile * distance
        World.world.send_projectile(attacker, Projectile.new(from, to, victim, graphic, flight.start_height,
                                                             flight.end_height, delay, arrival, flight.pitch,
                                                             flight.offset))
      end
      ticks_until(arrival)
    end

    # The tick (from now) a projectile landing on a client cycle hits: the
    # first one at or after it, and never this one.
    def ticks_until(cycle)
      [(cycle + CYCLES_PER_TICK - 1) / CYCLES_PER_TICK, 1].max
    end

    # The item a character's shots leave on the ground (an arrow, a dart),
    # or nil (the crystal bow's arrows). Asked before the shots use it up.
    def dropped_ammo(character)
      slot = ammo_slot(Weapons.profile_for(character))
      slot && character.equipment.get(slot)&.id
    end

    # Takes shots' worth of ammo from where the weapon fires it.
    def use_up(attacker, shots)
      slot = ammo_slot(Weapons.profile_for(attacker))
      return if slot.nil?

      equipment = attacker.equipment
      item = equipment.get(slot)
      left = item.amount - shots
      left.positive? ? equipment.set(slot, Item.new(item.id, left)) : equipment.reset(slot)
    end
  end
end
