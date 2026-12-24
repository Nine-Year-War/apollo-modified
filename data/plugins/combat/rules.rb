# Who may attack whom, where, and when. What the places themselves say is the
# areas plugin's: the Wilderness, multi-way combat, arenas and safe spots.

module Combat
  module Rules
    NOT_HERE = "You can't fight here."

    module_function

    # Whether one player may attack another where they stand. Returns nil if
    # so, or the message explaining why not.
    def refusal(attacker, victim)
      return 'You are dead!' if Combat.dying?(attacker)
      return 'That player is already dead.' if Combat.dying?(victim)

      place_refusal(attacker, victim)
    end

    # Whether where two players stand lets one attack the other: nil if so,
    # or the message. Areas decide first: an arena (pvp: true) lets anyone
    # fight inside it, a safe spot (pvp: false) nobody. An attack asks about
    # the tiles it is made between, which this tick's steps may lead to.
    def place_refusal(attacker, victim, from = attacker.position, to = victim.position)
      here, there = Areas.pvp(from), Areas.pvp(to)
      return NOT_HERE if here == false or there == false
      return nil if Combat.pvp_everywhere or (here and there)

      attacker_level = Wilderness.level(from)
      victim_level = Wilderness.level(to)
      return "You can't attack players outside the Wilderness." if attacker_level.zero?
      return 'That player is not in the Wilderness.' if victim_level.zero?

      difference = (attacker.skill_set.combat_level - victim.skill_set.combat_level).abs
      if difference > [attacker_level, victim_level].min
        return 'Your level difference is too great! You need to move deeper into the Wilderness.'
      end
      nil
    end

    # Whether players may fight each other on a tile at all, levels aside.
    def fighting_ground?(position)
      area = Areas.pvp(position)
      return area unless area.nil?

      Combat.pvp_everywhere or Wilderness.level(position).positive?
    end

    # Single-way combat: whilst two players are fighting, nobody else can
    # attack either of them. Each is protected where they stand: not in a
    # multi-way area, where any number may fight one. Asked before every
    # attack, so a crowd fighting in a multi-way area cannot follow its
    # victim out of it. Returns nil if allowed, or the message.
    def single_combat_refusal(attacker, victim)
      if fighting_someone_else?(victim, attacker) and not Areas.multi?(victim.position)
        'Someone else is fighting that player.'
      elsif fighting_someone_else?(attacker, victim) and not Areas.multi?(attacker.position)
        'You are already under attack!'
      end
    end

    # The players round a character that someone may also hit, for what hits
    # everyone there (bursts, barrages, Retribution): those they may attack,
    # themselves aside. Only in multi-way combat, and only the first few up
    # to a limit.
    def others_near(attacker, character, limit)
      others = []
      return others unless Areas.multi?(character.position)

      World.world.get_players_near(character, 1).each do |other|
        break if others.size == limit
        next if other == attacker or Combat.dying?(other) or not Areas.multi?(other.position)

        others << other if place_refusal(attacker, other).nil?
      end
      others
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
