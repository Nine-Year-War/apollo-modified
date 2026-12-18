# The fight itself: the per-tick CombatAction, and resolving attacks.
#
# How a fight fits the engine's pulse (every 600 ms, in this order):
#
#   1. incoming packets  - the "Attack" option starts a CombatAction
#   2. scheduled tasks   - each CombatAction runs: it approaches or attacks;
#                          attacks add animation, hit splat and facing blocks
#   3. synchronization   - movement is applied and every client is sent the
#                          blocks added in step 2, then the blocks are reset
#
# so a hit dealt in step 2 is on screen in the same tick.

require 'java'
java_import 'org.apollo.game.action.Action'
java_import 'org.apollo.game.event.impl.SetPlayerActionEvent'
java_import 'org.apollo.game.model.Animation'

module Combat
  # Fights a target until either stops, dies, logs out or gets away. Runs
  # every tick: approaching when out of reach, attacking when the weapon is
  # ready.
  class CombatAction < Action
    attr_reader :target

    def initialize(attacker, target)
      super(1, true, attacker)
      @target = target
      @engaged = false
    end

    def execute
      attacker = character
      return stop unless Combat.can_continue?(attacker, @target)

      unless @engaged
        attacker.interact_with @target
        @engaged = true
      end

      combat_style = Combat.combat_style_for(attacker)
      if combat_style.in_reach?(attacker.position, @target.position)
        attacker.walking_queue.clear
        Combat.attack(attacker, @target, combat_style) if Combat.ready_to_attack?(attacker)
      else
        combat_style.approach(attacker, @target.position)
      end
    end

    # Stops facing the target on the next tick, so a face block added this
    # tick (e.g. a fight ended by the first blow) still reaches clients. A
    # fight started in the meantime keeps its own facing.
    def stop
      super
      fighter = character
      schedule 1 do |task|
        fighter.reset_interaction unless fighter.action.is_a?(CombatAction)
        task.stop
      end
    end

    # Attacking the target being fought already does not restart the fight.
    def equals(other)
      other.is_a?(CombatAction) and other.target == @target
    end
  end

  module_function

  # --- the public API, for other plugins ------------------------------------

  # Starts a fight, if the rules allow it.
  def start(attacker, victim)
    refusal = Rules.refusal(attacker, victim) || Rules.single_combat_refusal(attacker, victim)
    if refusal
      attacker.send_message refusal
    else
      attacker.start_action CombatAction.new(attacker, victim)
    end
  end

  # Whether a player fought too recently to log out.
  def logout_locked?(player)
    Rules.logout_locked?(player)
  end

  # --- the fight -------------------------------------------------------------

  # The combat style a character fights with: melee, for now. Ranged and
  # magic (1.0.5) are chosen here, e.g. by the weapon or the autocast spell.
  def combat_style_for(character)
    Melee
  end

  def ready_to_attack?(attacker)
    State.get(attacker, State::NEXT_ATTACK_TICK, 0) <= Combat.tick
  end

  # Checked every tick of a fight.
  def can_continue?(attacker, victim)
    return false unless victim.active? and attacker.active?
    return false if dying?(attacker) or dying?(victim)
    return false if attacker.position.height != victim.position.height

    here, there = attacker.position, victim.position
    return false if [(here.x - there.x).abs, (here.y - there.y).abs].max > MAX_CHASE_DISTANCE

    refusal = Rules.refusal(attacker, victim)
    attacker.send_message refusal if refusal
    refusal.nil?
  end

  # Performs one attack with a combat style.
  def attack(attacker, victim, combat_style)
    now = Combat.tick
    weapon = Equipment.weapon_for(attacker)
    style = Styles.of(attacker)

    damage = combat_style.roll(attacker, victim, weapon, style)

    attacker.play_animation Animation.new(weapon.attack_animation)
    State.set(attacker, State::ATTACK_ANIM_TICK, now)
    State.set(attacker, State::NEXT_ATTACK_TICK, now + weapon.speed)
    State.set(attacker, State::LAST_COMBAT_TICK, now)

    resolve_hit(attacker, victim, damage, style)
  end

  # Lands a hit, whatever combat style dealt it: the damage, the victim's
  # block animation, experience, and then death or retaliation.
  def resolve_hit(attacker, victim, damage, style)
    now = Combat.tick
    dealt = victim.damage(damage)
    State.set(victim, State::LAST_ATTACKER, attacker)
    State.set(victim, State::LAST_HIT_TICK, now)
    State.set(victim, State::LAST_COMBAT_TICK, now)

    # an attack animation this tick takes priority over blocking
    unless State.get(victim, State::ATTACK_ANIM_TICK) == now
      victim.play_animation Animation.new(Equipment.weapon_for(victim).block_animation)
    end

    award_experience(attacker, style, dealt)

    if victim.dead?
      attacker.stop_action
      kill(victim, attacker)
    else
      retaliate(victim, attacker)
    end
  end

  def award_experience(attacker, style, dealt)
    return if dealt <= 0

    skills = attacker.skill_set
    trained = style.trained_skills
    trained.each { |id| skills.add_experience(id, dealt * EXPERIENCE_PER_DAMAGE / trained.size) }
    skills.add_experience(Skill::HITPOINTS, dealt * HITPOINTS_EXPERIENCE_PER_DAMAGE)
  end

  # An idle victim with auto retaliate on fights back.
  def retaliate(victim, attacker)
    return unless auto_retaliate?(victim)
    return unless victim.action.nil? and victim.walking_queue.size.zero?

    victim.start_action CombatAction.new(victim, attacker)
  end
end

on :login do |player|
  player.send SetPlayerActionEvent.new(Combat::ATTACK_OPTION, 'Attack', true)

  # a player who logged out whilst dying comes back respawned
  Combat.respawn(player) if player.dead?
end

on :player_option, Combat::ATTACK_OPTION do |player, target|
  Combat.start(player, target)
end
