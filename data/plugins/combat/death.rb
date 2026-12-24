# Death and respawn: who gets the kill, the death sequence, and coming back.
# What is lost by it is in drops.rb.

require 'java'
java_import 'org.apollo.game.model.Animation'
java_import 'org.apollo.game.model.Player'
java_import 'org.apollo.game.model.RunEnergy'
java_import 'org.apollo.game.model.Skill'
java_import 'org.apollo.game.scheduling.ScheduledTask'

module Combat
  # Who dealt a character how much damage. The player who dealt the most gets
  # the kill, and the items: not whoever lands the last blow.
  module Credit
    # The damage a character has taken: the tick it was last hurt, and each
    # player's share, by their encoded name.
    Taken = Struct.new(:last_tick, :shares)

    # A player and the damage they have dealt.
    Share = Struct.new(:player, :damage)

    module_function

    # Counts damage a character dealt another. Damage from before the victim
    # last went a minute unhurt no longer counts.
    def add(victim, attacker, damage)
      return unless damage.positive? and attacker.is_a?(Player)

      now = Combat.tick
      taken = State.get(victim, State::DAMAGE_TAKEN)
      if taken.nil? or now - taken.last_tick >= DAMAGE_MEMORY_TICKS
        State.set(victim, State::DAMAGE_TAKEN, taken = Taken.new(now, {}))
      end
      taken.last_tick = now
      # by name: a player who logged out and in again is the same one
      share = (taken.shares[attacker.encoded_name] ||= Share.new(attacker, 0))
      share.player = attacker
      share.damage += damage
    end

    # The player who gets the kill of a character: who dealt it the most
    # damage, the killer if they dealt as much. Nil if no player hurt it.
    def winner(victim, killer)
      taken = State.get(victim, State::DAMAGE_TAKEN)
      return (killer if killer.is_a?(Player)) if taken.nil?

      taken.shares.values.max_by { |share| [share.damage, share.player == killer ? 1 : 0] }.player
    end
  end

  # Plays the death sequence, timed from the tick of the killing blow: the
  # death animation on the next, then, after DEATH_TICKS, its items land where
  # the character died and it respawns. Until then the player cannot move or
  # act (GameSession ignores all but their buttons and chat), or leave the
  # world (Rules.logout_locked?).
  class DeathSequence < ScheduledTask
    # Starts the death of a character, whose items go to the player with an
    # encoded name, all but a number it keeps (nil if that is not known: then
    # it keeps everything).
    def initialize(victim, loot_owner, kept_count)
      super(1, true)
      @victim = victim
      @loot_owner = loot_owner
      @kept_count = kept_count
      @killed_at = Combat.tick
    end

    # Whatever goes wrong on a tick, there is the next one: the scheduler
    # would drop a task that raises, and leave its victim dead.
    def execute
      safely('dying', @victim) { advance }
    end

    def advance
      # the server stopped: they come back with everything (see on :login)
      return stop unless @victim.active?

      @victim.walking_queue.clear # a push or a step from before the blow

      ticks = Combat.tick - @killed_at
      if ticks == 1
        @victim.play_animation Animation.new(DEATH_ANIMATION)
      elsif ticks >= DEATH_TICKS
        lose_items
        Combat.respawn(@victim)
        stop # and not before: if that went wrong, it is tried again
        @victim.send_message 'Oh dear, you are dead!'
      end
    end

    # Has the victim lose its items, once: that this has been tried is noted
    # first, so whatever goes wrong with it, nothing is lost twice.
    def lose_items
      kept_count, @kept_count = @kept_count, nil
      return unless kept_count and @victim.is_a?(Player)

      safely('losing items', @victim) { Drops.lose_items(@victim, @loot_owner, kept_count) }
    end
  end

  # Starts the death of a character killed by another (or by nobody: nil).
  # What it keeps is settled first, with its skull and Protect Item as the
  # blow found them. Then its prayers go out at once, Retribution striking
  # back first. The way back to life is set before any of that can go wrong:
  # nobody may be left dead.
  def self.kill(victim, killer)
    return if dying?(victim) # already on its way out (two blows, Retribution)

    winner = safely('giving a kill', victim) { Credit.winner(victim, killer) } || victim
    kept_count = safely('settling what is kept', victim) { Drops.kept_count(victim) } if victim.is_a?(Player)
    start_death DeathSequence.new(victim, winner.encoded_name, kept_count), victim

    safely('what a death brings', victim) do
      victim.stop_action
      victim.reset_interaction
      victim.interface_set.close if victim.is_a?(Player) # a bank left open could still be used
      retribution = Prayer.retribution(victim)
      Prayer.deactivate_all(victim)
      winner.send_message "You have defeated #{victim.name}!" if winner.active? and winner != victim
      strike_back(victim, killer, retribution) if retribution
    end
  end

  # Starts the death of a player who has no Hitpoints and yet is not dying.
  # There should be none (see Combat.hurt), but something may go wrong at any
  # point, and they could do nothing about it themselves: a player without
  # Hitpoints cannot act. Nobody knows what they were to lose, so they keep
  # everything.
  def self.notice_death(player)
    return if not player.dead? or dying?(player)

    LOGGER.warning("#{player.name} was left dead, bringing them back.")
    start_death DeathSequence.new(player, player.encoded_name, nil), player
  end

  # Marks a character as dying and sets off its death, which is made already:
  # were it to fail after the mark, nobody would ever take that away.
  def self.start_death(sequence, victim)
    State.set(victim, State::DYING, true)
    World.world.schedule(sequence)
  end

  # Retribution: hits those standing next to the dying character, each for up
  # to a maximum: its killer (nil if nobody was), if it may be fought from
  # there, and in multi-way combat everyone it could have fought. One it kills
  # may strike back in turn.
  def self.strike_back(victim, killer, max)
    targets = Rules.others_near(victim, victim, Float::INFINITY)
    if killer and killer != victim and next_to?(victim, killer) and not targets.include?(killer) and
       Rules.place_refusal(victim, killer).nil?
      targets.unshift(killer)
    end
    targets.each do |target|
      next if not target.active? or dying?(target)

      hurt(target, victim, rand(0..max))
    end
  end

  # Whether two characters stand within a tile of each other.
  def self.next_to?(character, other)
    here, there = character.position, other.position
    here.height == there.height and [(here.x - there.x).abs, (here.y - there.y).abs].max <= 1
  end

  # Restores every skill to its full level.
  def self.restore_stats(character)
    skills = character.skill_set
    (0...skills.size).each do |id|
      skill = skills.get_skill(id)
      skills.set_skill(id, Skill.new(skill.experience, skill.maximum_level, skill.maximum_level))
    end
  end

  # Restores a character's stats, special and run energy, ends its fight
  # (a freeze, a stun, a Tele Block, Charge, poison), takes its skull away and
  # moves it to the respawn point. It counts as dying until the very end, so
  # nothing can touch it halfway, and until all of what it cannot do without
  # has worked. The rest is each on its own.
  def self.respawn(character)
    restore_stats(character)
    character.release_movement
    character.busy_until = 0
    character.stop_animation
    character.teleport RESPAWN_POSITION

    safely('forgetting hits', character) { Hits.forget(character) }
    safely('restoring energy', character) { restore_energy(character) }
    safely('taking a skull', character) { Skulls.died(character) } if character.is_a?(Player)
    State.clear_fight(character)
  end

  # Restores a character's special and run energy.
  def self.restore_energy(character)
    Specials.set_energy(character, SPECIAL_ENERGY_MAX)
    Specials.set_active(character, false)
    character.run_energy.energy = RunEnergy::MAXIMUM if character.is_a?(Player)
  end
end
