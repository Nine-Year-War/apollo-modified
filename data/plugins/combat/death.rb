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
    # encoded name, all but a number it keeps.
    def initialize(victim, loot_owner, kept_count)
      super(1, true)
      @victim = victim
      @loot_owner = loot_owner
      @kept_count = kept_count
      @killed_at = Combat.tick
    end

    def execute
      unless @victim.active?
        stop # the server stopped: they come back with everything (see on :login)
        return
      end

      @victim.walking_queue.clear # a push or a step from before the blow

      ticks = Combat.tick - @killed_at
      if ticks == 1
        @victim.play_animation Animation.new(DEATH_ANIMATION)
      elsif ticks >= DEATH_TICKS
        stop # first: whatever fails below, nobody dies of the same blow twice
        finish
      end
    end

    # Each on its own, so one failing does not stop the other.
    def finish
      if @victim.is_a?(Player)
        Combat.safely('losing items', @victim) { Drops.lose_items(@victim, @loot_owner, @kept_count) }
      end
      Combat.respawn(@victim)
      @victim.send_message 'Oh dear, you are dead!'
    end
  end

  # Starts the death of a character killed by another (or by nobody: nil).
  # What it keeps is settled first, with its skull and Protect Item as the
  # blow found them. Then its prayers go out at once, Retribution striking
  # back first.
  def self.kill(victim, killer)
    return if dying?(victim) # already on its way out (two blows, Retribution)

    State.set(victim, State::DYING, true)
    victim.stop_action
    victim.reset_interaction
    winner = Credit.winner(victim, killer) || victim
    if victim.is_a?(Player)
      victim.interface_set.close # a bank left open could still be used
      kept_count = Drops.kept_count(victim)
    end
    retribution = Prayer.retribution(victim)
    Prayer.deactivate_all(victim)
    winner.send_message "You have defeated #{victim.name}!" if winner.active? and winner != victim
    strike_back(victim, killer, retribution) if retribution
    World.world.schedule DeathSequence.new(victim, winner.encoded_name, kept_count)
  end

  # Retribution: hits those standing next to the dying character, each for up
  # to a maximum: its killer (nil if nobody was), and in multi-way combat
  # everyone it could have fought. One it kills may strike back in turn.
  def self.strike_back(victim, killer, max)
    targets = Rules.others_near(victim, victim, Float::INFINITY)
    targets.unshift(killer) if killer and killer != victim and next_to?(victim, killer) and not targets.include?(killer)
    targets.each do |target|
      next if not target.active? or dying?(target)

      Credit.add(target, victim, target.damage(rand(0..max)))
      kill(target, victim) if target.dead?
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
  # moves it to the respawn point.
  def self.respawn(character)
    restore_stats(character)
    State.clear_fight(character)
    character.release_movement
    character.busy_until = 0
    Hits.forget(character)
    Specials.set_energy(character, SPECIAL_ENERGY_MAX)
    Specials.set_active(character, false)
    if character.is_a?(Player)
      character.run_energy.energy = RunEnergy::MAXIMUM
      Skulls.died(character)
    end
    character.stop_animation
    character.teleport RESPAWN_POSITION
  end
end
