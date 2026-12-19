# Recovery over time: special attack energy, Hitpoints, and stats that a
# special or (later) a potion has boosted or drained.
#
# Each player recovers every SPECIAL_RESTORE_TICKS and RECOVERY_TICKS, but not
# all on the same tick: a player is due when the tick and their index agree
# modulo the period, so the work is spread evenly over every tick (with 2000
# players online, 40 a tick for energy and 20 for stats) instead of arriving
# all at once.

require 'java'
java_import 'org.apollo.game.model.Skill'

module Combat
  module Recovery
    module_function

    # Calls the block with every online player due on a tick (by default
    # this one) for something that happens once a period.
    def each_due(period, tick = Combat.tick)
      repository = World.world.player_repository
      index = tick % period
      index += period if index.zero? # indices start at 1
      while index <= repository.capacity
        player = repository.get(index)
        yield player if player
        index += period
      end
    end

    # Gives a player back some special attack energy.
    def restore_special_energy(player)
      energy = Specials.energy(player)
      Specials.set_energy(player, energy + SPECIAL_RESTORE_AMOUNT) if energy < SPECIAL_ENERGY_MAX
    end

    # Moves a player's stats one level back towards normal: Hitpoints heal,
    # boosts wear off and drains recover. Prayer only comes back by praying at
    # an altar, so it is left alone.
    def restore_stats(player)
      return if Combat.dying?(player)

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

schedule(1) do |task|
  Combat::Recovery.each_due(Combat::SPECIAL_RESTORE_TICKS) { |player| Combat::Recovery.restore_special_energy(player) }
  Combat::Recovery.each_due(Combat::RECOVERY_TICKS) { |player| Combat::Recovery.restore_stats(player) }
end
