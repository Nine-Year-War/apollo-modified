# What comes back over time: special attack energy, and players left dead by
# something that went wrong (see Combat.notice_death). (Hitpoints and other
# skills go back to normal by themselves: the engine does that, whatever
# plugins are loaded. See SkillNormalizationTask.)
#
# Each player gets some energy back every SPECIAL_RESTORE_TICKS, but not all on
# the same tick: a player is due when the tick and their index agree modulo the
# period, so the work is spread evenly over every tick (with 2000 players
# online, 40 a tick) instead of arriving all at once.

require 'java'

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

    # Sees to everyone due on this tick.
    def pulse
      each_due(SPECIAL_RESTORE_TICKS) do |player|
        safely('restoring special energy', player) { restore_special_energy(player) }
      end
      each_due(NOTICE_DEATH_TICKS) do |player|
        safely('noticing a death', player) { Combat.notice_death(player) }
      end
    end

    # Gives a player back some special attack energy.
    def restore_special_energy(player)
      energy = Specials.energy(player)
      Specials.set_energy(player, energy + SPECIAL_RESTORE_AMOUNT) if energy < SPECIAL_ENERGY_MAX
    end
  end
end

schedule(1) { |task| safely('recovery') { Combat::Recovery.pulse } }
