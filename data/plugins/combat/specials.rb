# Special attacks: the energy bar on the combat tab, and what each special
# weapon does with it.
#
# A Special has a kind:
#
#   :attack   - switching it on makes the next attack special: its own
#               animation and graphics, accuracy and damage multipliers, and
#               possibly more than one hit
#   :instant  - as :attack, but if the player is fighting a target in reach
#               the attack happens at once, without waiting for the weapon
#               (the granite maul)
#   :shove    - the next attack deals no damage but pushes the target a tile
#               away and stuns it (the dragon spear)
#   :self     - happens at once, without a target: an effect on the wielder,
#               such as a stat boost (the dragon battleaxe)
#
# How an :attack lands:
#
#   accuracy       - multiplies the attack roll
#   accuracy_rolls - how many attack rolls are made against the one defence
#                    roll; the highest counts (the dragon scimitar makes 2)
#   damage         - multiplies the maximum hit
#   outcome        - :roll, the usual accuracy and damage rolls;
#                    :always_hits, a damage roll whatever the accuracy (the
#                    magic longbow); or :all_or_nothing, the maximum hit with
#                    ALL_OR_NOTHING_CHANCE, otherwise 0, whatever the
#                    accuracy (the abyssal whip)
#   hits           - how many hits; a ranged special fires one projectile
#                    for each (and needs the ammo for them)
#   projectile     - a ranged special's projectile graphic, in place of the
#                    ammo's; its graphic replaces the ammo's draw graphic
#   on_hit         - a Proc called as each hit lands, with the attacker, the
#                    victim and the damage dealt (the Seercull's Soulshot)
#
# Energy is a percentage. It comes back SPECIAL_RESTORE_AMOUNT at a time (see
# recovery.rb), is saved with the player, and refills on death.
#
# To add a special, add it to BY_ITEM. Its effect, if any, is a Proc called
# with the attacker and the target (nil for :self specials).

require 'java'
java_import 'org.apollo.game.event.impl.ConfigEvent'
java_import 'org.apollo.game.model.Animation'
java_import 'org.apollo.game.model.Graphic'
java_import 'org.apollo.game.model.Player'
java_import 'org.apollo.game.model.Skill'

module Combat
  Special = Data.define(:name, :energy, :kind, :animation, :graphic, :target_graphic, :accuracy,
                        :accuracy_rolls, :damage, :outcome, :hits, :projectile, :shout, :effect, :on_hit) do
    def self.of(name:, energy:, animation:, kind: :attack, graphic: nil, target_graphic: nil, accuracy: 1.0,
                accuracy_rolls: 1, damage: 1.0, outcome: :roll, hits: 1, projectile: nil, shout: nil, effect: nil,
                on_hit: nil)
      new(name:, energy:, kind:, animation:, graphic:, target_graphic:, accuracy:, accuracy_rolls:, damage:,
          outcome:, hits:, projectile:, shout:, effect:, on_hit:)
    end

    # Whether switching it on performs it straight away, rather than arming
    # the next attack.
    def immediate?
      kind == :self
    end
  end

  module Specials
    # Graphics are [id, height]: 100 is about chest height.
    SPOT_HEIGHT = 100

    # Rampage: drains 10% of Attack, Defence, Ranged and Magic, and boosts
    # Strength by 10 plus a quarter of the levels drained.
    RAMPAGE = lambda do |attacker, _target|
      skills = attacker.skill_set
      drained = [Skill::ATTACK, Skill::DEFENCE, Skill::RANGED, Skill::MAGIC].sum do |id|
        skill = skills.get_skill(id)
        amount = skill.current_level / 10
        Specials.set_level(attacker, id, skill.current_level - amount)
        amount
      end
      strength = skills.get_skill(Skill::STRENGTH)
      Specials.set_level(attacker, Skill::STRENGTH, strength.maximum_level + 10 + drained / 4)
    end

    # Sever: the victim stops running and cannot run again for
    # SEVER_NO_RUN_TICKS (see org.apollo.game.model.RunEnergy). Only players
    # run on their own; a victim already dying is left alone.
    SEVERED_MESSAGE = "You've been injured and can't run!"

    SEVER = lambda do |_attacker, target|
      next unless target.is_a?(Player) and not Combat.dying?(target)

      target.run_energy.disable(SEVER_NO_RUN_TICKS)
      target.send_message SEVERED_MESSAGE
    end

    # Sanctity: boosts Defence by 8.
    SANCTITY = lambda do |attacker, _target|
      defence = attacker.skill_set.get_skill(Skill::DEFENCE)
      Specials.set_level(attacker, Skill::DEFENCE, [defence.current_level, defence.maximum_level + 8].max)
    end

    # Soulshot: lowers the victim's Magic by the damage dealt.
    SOULSHOT = lambda do |_attacker, victim, dealt|
      magic = victim.skill_set.get_skill(Skill::MAGIC)
      Specials.set_level(victim, Skill::MAGIC, magic.current_level - dealt) if dealt.positive?
    end

    DRAGON_DAGGER = Special.of(name: 'Puncture', energy: 25, animation: 1062, graphic: [252, SPOT_HEIGHT],
                               accuracy: 1.15, damage: 1.15, hits: 2)
    DRAGON_SPEAR = Special.of(name: 'Shove', energy: 25, kind: :shove, animation: 1064,
                              graphic: [253, SPOT_HEIGHT], target_graphic: [254, SPOT_HEIGHT])

    BY_ITEM = {
      1215 => DRAGON_DAGGER, 1231 => DRAGON_DAGGER, 5680 => DRAGON_DAGGER, 5698 => DRAGON_DAGGER,
      1305 => Special.of(name: 'Cleave', energy: 25, animation: 1058, graphic: [248, SPOT_HEIGHT], damage: 1.25),
      1434 => Special.of(name: 'Shatter', energy: 25, animation: 1060, graphic: [251, SPOT_HEIGHT],
                         accuracy: 1.25, damage: 1.5),
      4587 => Special.of(name: 'Sever', energy: 55, animation: 1872, graphic: [347, SPOT_HEIGHT], accuracy: 1.1,
                         accuracy_rolls: 2, effect: SEVER),
      3204 => Special.of(name: 'Sweep', energy: 30, animation: 1203, graphic: [282, SPOT_HEIGHT], damage: 1.1),
      4151 => Special.of(name: 'Energy Drain', energy: 50, animation: 1658, target_graphic: [341, SPOT_HEIGHT],
                         outcome: :all_or_nothing),
      4153 => Special.of(name: 'Quick Smash', energy: 50, kind: :instant, animation: 1667,
                         graphic: [340, SPOT_HEIGHT]),
      1249 => DRAGON_SPEAR, 1263 => DRAGON_SPEAR, 3176 => DRAGON_SPEAR, 5716 => DRAGON_SPEAR, 5730 => DRAGON_SPEAR,
      # Snapshot: two arrows in quick succession. Powershot: an arrow that
      # always hits.
      861 => Special.of(name: 'Snapshot', energy: 55, animation: 1074, graphic: [256, SPOT_HEIGHT], projectile: 249,
                        hits: 2),
      859 => Special.of(name: 'Powershot', energy: 35, animation: 426, graphic: [250, SPOT_HEIGHT], projectile: 249,
                        outcome: :always_hits),
      6724 => Special.of(name: 'Soulshot', energy: 100, animation: 426, graphic: [472, SPOT_HEIGHT], projectile: 473,
                         on_hit: SOULSHOT),
      1377 => Special.of(name: 'Rampage', energy: 100, kind: :self, animation: 1056, graphic: [246, 0],
                         shout: 'Raarrrrrgggggghhhhhhh!', effect: RAMPAGE),
      35 => Special.of(name: 'Sanctity', energy: 100, kind: :self, animation: 1057, graphic: [247, 0],
                       shout: 'For Camelot!', effect: SANCTITY),
    }.freeze

    NOT_ENOUGH_ENERGY = 'You do not have enough special attack energy left.'

    module_function

    # The special attack of the weapon a character wields, or nil.
    def of(character)
      BY_ITEM[Weapons.profile_for(character).item_id]
    end

    def energy(player)
      State.get(player, State::SPECIAL_ENERGY, SPECIAL_ENERGY_MAX)
    end

    def set_energy(player, energy)
      energy = energy.clamp(0, SPECIAL_ENERGY_MAX)
      State.set(player, State::SPECIAL_ENERGY, energy)
      player.send ConfigEvent.new(Configs::SPECIAL_ENERGY, energy * 10)
    end

    def active?(player)
      State.get(player, State::SPECIAL_ACTIVE) == true
    end

    def set_active(player, active)
      State.set(player, State::SPECIAL_ACTIVE, active)
      player.send ConfigEvent.new(Configs::SPECIAL_ACTIVE, active ? 1 : 0)
    end

    # The special the player's next attack will use, or nil. Switches the bar
    # off, with a message, if the energy has run out since it was switched on.
    def armed(player)
      special = of(player)
      return nil unless special and active?(player)

      unless energy(player) >= special.energy
        player.send_message NOT_ENOUGH_ENERGY
        set_active(player, false)
        return nil
      end
      special
    end

    # Uses up a special's energy and switches the bar off.
    def spend(player, special)
      set_energy(player, energy(player) - special.energy)
      set_active(player, false)
    end

    # The special attack button was clicked.
    def clicked(player)
      special = of(player)
      return if special.nil? or Combat.dying?(player)

      if active?(player)
        set_active(player, false)
      elsif energy(player) < special.energy
        player.send_message NOT_ENOUGH_ENERGY
      elsif special.immediate?
        perform_on_self(player, special)
      else
        set_active(player, true)
        Combat.instant_special(player) if special.kind == :instant
      end
    end

    # Performs a special that needs no target.
    def perform_on_self(player, special)
      spend(player, special)
      show(player, special, nil)
      special.effect&.call(player, nil)
    end

    # Plays a special's animation, graphics and shout.
    def show(attacker, special, target)
      attacker.play_animation Animation.new(special.animation)
      attacker.play_graphic Graphic.new(special.graphic[0], 0, special.graphic[1]) if special.graphic
      if special.target_graphic and target
        target.play_graphic Graphic.new(special.target_graphic[0], 0, special.target_graphic[1])
      end
      attacker.force_chat special.shout if special.shout
    end

    # Sets a skill's current level, keeping its experience.
    def set_level(character, id, level)
      skills = character.skill_set
      skill = skills.get_skill(id)
      skills.set_skill(id, Skill.new(skill.experience, [level, 0].max, skill.maximum_level))
    end
  end
end
