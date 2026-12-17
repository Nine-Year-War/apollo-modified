# Death and respawn.

require 'java'
java_import 'org.apollo.game.model.Animation'
java_import 'org.apollo.game.model.Skill'
java_import 'org.apollo.game.scheduling.ScheduledTask'

module Combat
  # Per-character combat state, kept in Character attributes so it is
  # dropped when the player logs out.
  module State
    NEXT_ATTACK_TICK  = 'combat.next_attack_tick'   # tick the next attack may land on
    LAST_HIT_TICK     = 'combat.last_hit_tick'      # tick this character was last hit
    LAST_ATTACKER     = 'combat.last_attacker'      # who last hit this character
    LAST_COMBAT_TICK  = 'combat.last_combat_tick'   # last hit given or taken (logout lock)
    ATTACK_ANIM_TICK  = 'combat.attack_anim_tick'   # tick of the last attack animation
    STYLE             = 'combat.style'
    AUTO_RETALIATE    = 'combat.auto_retaliate'
    DYING             = 'combat.dying'

    ALL = [NEXT_ATTACK_TICK, LAST_HIT_TICK, LAST_ATTACKER, LAST_COMBAT_TICK, ATTACK_ANIM_TICK, DYING].freeze
  end

  def self.tick
    World.world.tick
  end

  def self.dying?(character)
    character.get_attribute(State::DYING) == true
  end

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
        stop # logged out whilst dying: restored at their next login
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
    victim.set_attribute(State::DYING, true)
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

  # Restores a character's stats and moves it to the respawn point.
  def self.respawn(character)
    restore_stats(character)
    State::ALL.each { |key| character.remove_attribute(key) }
    character.stop_animation
    character.teleport RESPAWN_POSITION
  end
end
