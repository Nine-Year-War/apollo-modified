# Death and respawn.

require 'java'
java_import 'org.apollo.game.model.Animation'
java_import 'org.apollo.game.model.Player'
java_import 'org.apollo.game.model.RunEnergy'
java_import 'org.apollo.game.model.Skill'
java_import 'org.apollo.game.scheduling.ScheduledTask'

module Combat
  # Plays the death sequence: the death animation on the first tick, then a
  # respawn. The player cannot move or act until it completes.
  class DeathSequence < ScheduledTask
    def initialize(victim)
      super(1, false)
      @victim = victim
      @ticks = 0
    end

    def execute
      unless @victim.active?
        stop # logged out whilst dying: respawned at their next login
        return
      end

      @ticks += 1
      @victim.walking_queue.clear # ignore clicks whilst dying

      if @ticks == 1
        @victim.play_animation Animation.new(DEATH_ANIMATION)
      elsif @ticks >= DEATH_TICKS
        Combat.respawn(@victim)
        @victim.send_message 'Oh dear, you are dead!'
        stop
      end
    end
  end

  # Starts the death of a character killed by another: its prayers go out
  # at once, Retribution striking back first.
  def self.kill(victim, killer)
    return if dying?(victim) # already on its way out (two blows, Retribution)

    State.set(victim, State::DYING, true)
    victim.stop_action
    victim.reset_interaction
    retribution = Prayer.retribution(victim)
    Prayer.deactivate_all(victim)
    killer.send_message "You have defeated #{victim.name}!" if killer.active?
    strike_back(victim, killer, retribution) if retribution
    World.world.schedule DeathSequence.new(victim)
  end

  # Retribution: hits the killer, if it stands next to the dying character,
  # for up to a maximum. In single-way combat the killer is the only enemy
  # who can be there.
  def self.strike_back(victim, killer, max)
    return unless killer.active? and not dying?(killer)

    here, there = victim.position, killer.position
    return unless here.height == there.height and [(here.x - there.x).abs, (here.y - there.y).abs].max <= 1

    killer.damage(rand(0..max))
    kill(killer, victim) if killer.dead?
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
  # (a freeze, a stun, a Tele Block, Charge) and moves it to the respawn
  # point.
  def self.respawn(character)
    restore_stats(character)
    State.clear_fight(character)
    character.release_movement
    Hits.forget(character)
    Specials.set_energy(character, SPECIAL_ENERGY_MAX)
    Specials.set_active(character, false)
    character.run_energy.energy = RunEnergy::MAXIMUM if character.is_a?(Player)
    character.stop_animation
    character.teleport RESPAWN_POSITION
  end
end
