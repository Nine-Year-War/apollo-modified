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

  # Starts the death of a character killed by another.
  def self.kill(victim, killer)
    State.set(victim, State::DYING, true)
    victim.stop_action
    victim.reset_interaction
    killer.send_message "You have defeated #{victim.name}!"
    World.world.schedule DeathSequence.new(victim)
  end

  # Restores every skill to its full level.
  def self.restore_stats(character)
    skills = character.skill_set
    (0...skills.size).each do |id|
      skill = skills.get_skill(id)
      skills.set_skill(id, Skill.new(skill.experience, skill.maximum_level, skill.maximum_level))
    end
  end

  # Restores a character's stats, special and run energy, ends its fight and
  # moves it to the respawn point.
  def self.respawn(character)
    restore_stats(character)
    State.clear_fight(character)
    Specials.set_energy(character, SPECIAL_ENERGY_MAX)
    Specials.set_active(character, false)
    character.run_energy.energy = RunEnergy::MAXIMUM if character.is_a?(Player)
    character.stop_animation
    character.teleport RESPAWN_POSITION
  end
end
