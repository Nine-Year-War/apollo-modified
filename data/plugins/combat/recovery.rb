# Recovery over time: special attack energy, Hitpoints, and stats that a
# special or (later) a potion has boosted or drained.
#
# Stats move a level every RECOVERY_TICKS; the Rapid Heal prayer doubles the
# rate for Hitpoints, and Rapid Restore for drained stats (boosts wear off at
# the usual rate). So players are visited every half period, and on every
# other visit only those prayers act.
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
    # boosts wear off and drains recover. On a rapid-only visit (full is
    # false) only Hitpoints under Rapid Heal and drained stats under Rapid
    # Restore move. Prayer only comes back by praying at an altar, so it is
    # left alone.
    def restore_stats(player, full = true)
      return if Combat.dying?(player)

      rapid_heal = Prayer.active?(player, :rapid_heal)
      rapid_restore = Prayer.active?(player, :rapid_restore)
      return unless full or rapid_heal or rapid_restore

      skills = player.skill_set
      (0...skills.size).each do |id|
        next if id == Skill::PRAYER

        skill = skills.get_skill(id)
        step = skill.maximum_level <=> skill.current_level
        next if step.zero?
        next unless full or (step.positive? and (id == Skill::HITPOINTS ? rapid_heal : rapid_restore))

        skills.set_skill(id, Skill.new(skill.experience, skill.current_level + step, skill.maximum_level))
      end
    end

    # Whether a visit on a tick, every half recovery period, is a full one:
    # every other visit to each player is.
    def full_visit?(tick)
      (tick / (RECOVERY_TICKS / 2)).even?
    end
  end
end

schedule(1) do |task|
  tick = Combat.tick
  Combat::Recovery.each_due(Combat::SPECIAL_RESTORE_TICKS) do |player|
    Combat.safely('restoring special energy', player) { Combat::Recovery.restore_special_energy(player) }
  end
  full = Combat::Recovery.full_visit?(tick)
  Combat::Recovery.each_due(Combat::RECOVERY_TICKS / 2) do |player|
    Combat.safely('restoring stats', player) { Combat::Recovery.restore_stats(player, full) }
  end
end
