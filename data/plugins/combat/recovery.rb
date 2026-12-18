# Recovery over time: special attack energy, Hitpoints, and stats that a
# special or (later) a potion has boosted or drained.
#
# Both run as one task for the whole world rather than one per player, so
# the cost is a pass over the players every SPECIAL_RESTORE_TICKS and
# RECOVERY_TICKS.

require 'java'
java_import 'org.apollo.game.model.Skill'

module Combat
  module Recovery
    module_function

    # Gives every online player back some special attack energy.
    def restore_special_energy
      World.world.player_repository.each do |player|
        energy = Specials.energy(player)
        Specials.set_energy(player, energy + SPECIAL_RESTORE_AMOUNT) if energy < SPECIAL_ENERGY_MAX
      end
    end

    # Moves every online player's stats one level back towards normal:
    # Hitpoints heal, boosts wear off and drains recover. Prayer only comes
    # back by praying at an altar, so it is left alone.
    def restore_stats
      World.world.player_repository.each do |player|
        next if Combat.dying?(player)

        skills = player.skill_set
        (0...skills.size).each do |id|
          next if id == Skill::PRAYER

          skill = skills.get_skill(id)
          step = skill.maximum_level <=> skill.current_level
          next if step.zero?

          skills.set_skill(id, Skill.new(skill.experience, skill.current_level + step, skill.maximum_level))
        end
      end
    end
  end
end

schedule(Combat::SPECIAL_RESTORE_TICKS) { |task| Combat::Recovery.restore_special_energy }
schedule(Combat::RECOVERY_TICKS) { |task| Combat::Recovery.restore_stats }
