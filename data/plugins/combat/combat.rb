# Melee combat between players.
#
# How it fits the engine's pulse (every 600 ms, in this order):
#
#   1. incoming packets  - the "Attack" option starts a CombatAction
#   2. scheduled tasks   - each CombatAction runs: it chases or attacks;
#                          attacks add animation, hit splat and facing blocks
#   3. synchronization   - movement is applied and every client is sent the
#                          blocks added in step 2, then the blocks are reset
#
# so a hit dealt in step 2 is on screen in the same tick.

require 'java'
java_import 'org.apollo.game.action.Action'
java_import 'org.apollo.game.event.impl.SetPlayerActionEvent'
java_import 'org.apollo.game.model.Animation'
java_import 'org.apollo.game.model.Position'
java_import 'org.apollo.game.model.Skill'

module Combat
  EXPERIENCE_PER_DAMAGE = 4.0
  HITPOINTS_EXPERIENCE_PER_DAMAGE = 4.0 / 3

  # Skills trained by each attack style.
  STYLE_SKILLS = {
    'accurate'   => [Skill::ATTACK].freeze,
    'aggressive' => [Skill::STRENGTH].freeze,
    'defensive'  => [Skill::DEFENCE].freeze,
    'controlled' => [Skill::ATTACK, Skill::STRENGTH, Skill::DEFENCE].freeze,
  }.freeze

  # Fights a target until either stops, dies, logs out or gets away. Runs
  # every tick: chasing when out of reach, attacking when the weapon is ready.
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

      if Combat.in_melee_range?(attacker.position, @target.position)
        attacker.walking_queue.clear
        Combat.attack(attacker, @target) if Combat.ready_to_attack?(attacker)
      else
        Combat.step_towards(attacker, @target.position)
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

  # The player's attack style, one of Formulas::STYLE_BONUSES' keys.
  def style(player)
    stored = player.get_attribute(State::STYLE)
    stored.nil? ? Formulas::DEFAULT_STYLE : stored.to_s
  end

  def auto_retaliate?(player)
    player.get_attribute(State::AUTO_RETALIATE) != false
  end

  def ready_to_attack?(attacker)
    (attacker.get_attribute(State::NEXT_ATTACK_TICK) || 0) <= Combat.tick
  end

  # Melee reaches the four tiles next to the target, not the diagonals.
  def in_melee_range?(from, to)
    from.height == to.height and (from.x - to.x).abs + (from.y - to.y).abs == 1
  end

  # Takes one step towards the nearest tile next to the target. There is no
  # collision data yet, so the path is a straight line.
  def step_towards(mover, target_position)
    x, y, height = target_position.x, target_position.y, target_position.height
    neighbours = [[x - 1, y], [x + 1, y], [x, y - 1], [x, y + 1]]
    here = mover.position
    dx, dy = neighbours.min_by { |nx, ny| [(nx - here.x).abs + (ny - here.y).abs, nx, ny] }

    queue = mover.walking_queue
    queue.clear
    queue.add_step Position.new(dx, dy, height)
  end

  # Whether one player may attack another here. Returns nil if so, or the
  # message explaining why not.
  def attack_refusal(attacker, victim)
    return 'You are dead!' if dying?(attacker)
    return 'That player is already dead.' if dying?(victim)
    return nil if pvp_everywhere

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
    now = Combat.tick
    victim_opponent = victim.get_attribute(State::LAST_ATTACKER)
    if victim_opponent && victim_opponent != attacker && victim_opponent.active? &&
       now - (victim.get_attribute(State::LAST_HIT_TICK) || 0) < SINGLE_COMBAT_TICKS
      return 'Someone else is fighting that player.'
    end

    attacker_opponent = attacker.get_attribute(State::LAST_ATTACKER)
    if attacker_opponent && attacker_opponent != victim && attacker_opponent.active? &&
       now - (attacker.get_attribute(State::LAST_HIT_TICK) || 0) < SINGLE_COMBAT_TICKS
      return 'You are already under attack!'
    end
    nil
  end

  # Starts a fight, if the rules allow it.
  def start_combat(attacker, victim)
    refusal = attack_refusal(attacker, victim) || single_combat_refusal(attacker, victim)
    if refusal
      attacker.send_message refusal
      return
    end
    attacker.start_action CombatAction.new(attacker, victim)
  end

  # Checked every tick of a fight.
  def can_continue?(attacker, victim)
    return false unless victim.active? and attacker.active?
    return false if dying?(attacker) or dying?(victim)
    return false if attacker.position.height != victim.position.height

    here, there = attacker.position, victim.position
    return false if [(here.x - there.x).abs, (here.y - there.y).abs].max > MAX_CHASE_DISTANCE

    refusal = attack_refusal(attacker, victim)
    attacker.send_message refusal if refusal
    refusal.nil?
  end

  # Performs one melee attack.
  def attack(attacker, victim)
    now = Combat.tick
    weapon = Equipment.weapon_for(attacker)
    victim_weapon = Equipment.weapon_for(victim)
    attack_style = style(attacker)

    damage = roll_damage(attacker, victim, weapon, attack_style)

    attacker.play_animation Animation.new(weapon.attack_animation)
    attacker.set_attribute(State::ATTACK_ANIM_TICK, now)
    attacker.set_attribute(State::NEXT_ATTACK_TICK, now + weapon.speed)
    attacker.set_attribute(State::LAST_COMBAT_TICK, now)

    dealt = victim.damage(damage)
    victim.set_attribute(State::LAST_ATTACKER, attacker)
    victim.set_attribute(State::LAST_HIT_TICK, now)
    victim.set_attribute(State::LAST_COMBAT_TICK, now)

    # an attack animation this tick takes priority over blocking
    unless victim.get_attribute(State::ATTACK_ANIM_TICK) == now
      victim.play_animation Animation.new(victim_weapon.block_animation)
    end

    award_experience(attacker, attack_style, dealt)

    if victim.dead?
      attacker.stop_action
      kill(victim, attacker)
    else
      retaliate(victim, attacker)
    end
  end

  def roll_damage(attacker, victim, weapon, attack_style)
    attack_style_bonus, strength_style_bonus, = Formulas::STYLE_BONUSES.fetch(attack_style)
    defence_style_bonus = Formulas::STYLE_BONUSES.fetch(style(victim))[2]

    attacker_skills, victim_skills = attacker.skill_set, victim.skill_set
    attack_roll = Formulas.attack_roll(attacker_skills.get_skill(Skill::ATTACK).current_level,
                                       attack_style_bonus, weapon.attack_bonus)
    defence_roll = Formulas.defence_roll(victim_skills.get_skill(Skill::DEFENCE).current_level,
                                         defence_style_bonus, Equipment.defence_bonus_for(victim))
    max_hit = Formulas.max_hit(attacker_skills.get_skill(Skill::STRENGTH).current_level,
                               strength_style_bonus, weapon.strength_bonus)

    Formulas.roll_damage(Formulas.hit_chance(attack_roll, defence_roll), max_hit)
  end

  def award_experience(attacker, attack_style, dealt)
    return if dealt <= 0

    skills = attacker.skill_set
    trained = STYLE_SKILLS.fetch(attack_style)
    trained.each { |id| skills.add_experience(id, dealt * EXPERIENCE_PER_DAMAGE / trained.size) }
    skills.add_experience(Skill::HITPOINTS, dealt * HITPOINTS_EXPERIENCE_PER_DAMAGE)
  end

  # An idle victim with auto retaliate on fights back.
  def retaliate(victim, attacker)
    return unless auto_retaliate?(victim)
    return unless victim.action.nil? and victim.walking_queue.size.zero?

    victim.start_action CombatAction.new(victim, attacker)
  end

  # Whether a player fought too recently to log out.
  def logout_locked?(player)
    Combat.tick - (player.get_attribute(State::LAST_COMBAT_TICK) || -LOGOUT_LOCK_TICKS) < LOGOUT_LOCK_TICKS
  end
end

on :login do |player|
  player.send SetPlayerActionEvent.new(Combat::ATTACK_OPTION_SLOT, 'Attack', true)

  # a player who logged out whilst dying comes back respawned
  Combat.respawn(player) if player.dead?
end

on :player_option, Combat::ATTACK_OPTION_SLOT do |player, target|
  Combat.start_combat(player, target)
end
