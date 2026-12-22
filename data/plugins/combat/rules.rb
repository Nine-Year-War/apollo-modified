# Who may attack whom, and when.

module Combat
  module Rules
    module_function

    # The Wilderness level at a position, or 0 outside the Wilderness.
    def wilderness_level(position)
      WILDERNESS.contains?(position) ? (position.y - WILDERNESS.min_y) / 8 + 1 : 0
    end

    # Whether one player may attack another where they stand. Returns nil if
    # so, or the message explaining why not.
    def refusal(attacker, victim)
      return 'You are dead!' if Combat.dying?(attacker)
      return 'That player is already dead.' if Combat.dying?(victim)
      return nil if Combat.pvp_everywhere

      attacker_level = wilderness_level(attacker.position)
      victim_level = wilderness_level(victim.position)
      return "You can't attack players outside the Wilderness." if attacker_level.zero?
      return 'That player is not in the Wilderness.' if victim_level.zero?

      difference = (attacker.skill_set.combat_level - victim.skill_set.combat_level).abs
      if difference > [attacker_level, victim_level].min
        return 'Your level difference is too great! You need to move deeper into the Wilderness.'
      end
      nil
    end

    # Single-way combat: whilst two players are fighting, nobody else can
    # attack either of them. Returns nil if allowed, or the message.
    def single_combat_refusal(attacker, victim)
      if fighting_someone_else?(victim, attacker)
        'Someone else is fighting that player.'
      elsif fighting_someone_else?(attacker, victim)
        'You are already under attack!'
      end
    end

    # Whether a character was recently hit by an active player other than
    # the one given.
    def fighting_someone_else?(character, other)
      opponent = State.get(character, State::LAST_ATTACKER)
      opponent && opponent != other && opponent.active? &&
        Combat.tick - State.get(character, State::LAST_HIT_TICK, 0) < SINGLE_COMBAT_TICKS
    end

    # Whether a player fought too recently to log out.
    def logout_locked?(player)
      return true if Combat.dying?(player) # what they lose must be settled first

      Combat.tick - State.get(player, State::LAST_COMBAT_TICK, -LOGOUT_LOCK_TICKS) < LOGOUT_LOCK_TICKS
    end
  end
end
