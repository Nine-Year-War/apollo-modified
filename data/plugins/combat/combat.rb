# The fight itself: the per-tick CombatAction, and resolving attacks.
#
# How a fight fits the engine's pulse (every 600 ms, in this order):
#
#   1. incoming packets  - the "Attack" option starts a CombatAction; combat
#                          tab buttons change the stance or the special bar
#   2. scheduled tasks   - each CombatAction runs, players' in PID order: it
#                          approaches or attacks; attacks add animation,
#                          graphic, hit splat and facing blocks
#   3. synchronization   - movement is applied and every client is sent the
#                          blocks added in steps 1 and 2, then they are reset
#
# so a hit dealt in step 1 or 2 is on screen in the same tick.
#
# Movement comes after the fight in that order, but in RuneScape a player
# moves and then tries to attack again in the same turn: a fighter who steps
# into reach attacks on that tick, not the next. The CombatAction does the
# same by checking reach from where the attacker's step will take it
# (WalkingQueue#getNextPosition). Players take their turns in PID order, so a
# target with a lower PID has already moved this tick: the attacker sees
# where it is going (Combat.position_seen).
#
# A melee hit lands at once. A ranged one lands when its projectile does, a
# tick or more later (hits.rb), and so does a spell (magic.rb); the damage,
# and the target's protection prayer, are settled when it is fired or cast.
# Either way the fight counts as started from the attack, for single-way
# combat and the logout lock.
#
# A spell cast from the spellbook on a player is the fight's next attack,
# once: then the fight stops, unless the player autocasts (autocast.rb).

require 'java'
java_import 'org.apollo.game.action.Action'
java_import 'org.apollo.game.model.Animation'
java_import 'org.apollo.game.model.EquipmentConstants'
java_import 'org.apollo.game.model.Player'
java_import 'org.apollo.game.model.Position'
java_import 'org.apollo.game.model.Skill'
java_import 'org.apollo.game.model.def.ItemDefinition'

module Combat
  # Fights a target until either stops, dies, logs out or gets away. Runs
  # every tick: approaching when out of reach, attacking when the weapon is
  # ready, including on the tick a step brings the attacker into reach.
  class CombatAction < Action
    # The target, and the spell chosen to cast at it next (or nil).
    attr_reader :target, :spell

    def initialize(attacker, target, spell = nil)
      super(1, true, attacker)
      @target = target
      @spell = spell
      @engaged = false
      State.set(attacker, State::CHASE, nil) # a new fight searches afresh
    end

    # Makes the next attack a spell, cast once (or, for nil, an attack with
    # the weapon or the autocast spell again).
    def cast(spell)
      @spell = spell
    end

    def execute
      attacker = character
      return stop unless Combat.can_continue?(attacker, @target)
      return if Combat.stunned?(attacker)

      unless @engaged
        attacker.interact_with @target
        @engaged = true
      end

      combat_style = @spell ? Magic : Combat.combat_style_for(attacker)
      if combat_style.nil?
        attacker.send_message UNSUPPORTED_WEAPON
        return stop
      end

      target_at = Combat.position_seen(@target, attacker)
      here = attacker.position
      if combat_style.in_reach?(attacker, here, target_at)
        attacker.walking_queue.clear
        attack(attacker, combat_style, here, target_at)
      elsif combat_style.approach(attacker, target_at)
        there = attacker.walking_queue.next_position
        attack(attacker, combat_style, there, target_at) if combat_style.in_reach?(attacker, there, target_at)
      else
        stop
      end
    end

    # Attacks from a tile, if the weapon is ready and the style can fire.
    def attack(attacker, combat_style, from, target_at)
      return unless Combat.ready_to_attack?(attacker)

      refusal = Rules.place_refusal(attacker, @target, from, target_at) ||
                Rules.single_combat_refusal(attacker, @target) || combat_style.refusal(attacker, @target)
      if refusal
        attacker.send_message refusal
        stop
      else
        Combat.attack(attacker, @target, combat_style, from, target_at)
        cast_once if @spell
      end
    end

    # A spell chosen from the spellbook is cast once. Then a player who
    # autocasts fights on with their autocast spell; anyone else stops.
    def cast_once
      @spell = nil
      stop unless Autocast.active?(character)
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

  UNSUPPORTED_WEAPON = "You can't fight with that weapon yet."

  # The block animation when holding a shield, and the names of the items
  # that count as one (the obsidian shield's name does not say so).
  SHIELD_BLOCK_ANIMATION = 1156
  SHIELD_NAMES = /shield|\Atoktz-ket-xil\z/

  # Whether each item id seen in the shield slot counts as a shield, so the
  # name is only checked once per item.
  @shields = {}

  module_function

  # --- the public API, for other plugins ------------------------------------

  # Starts a fight, if the rules allow it: with the player's weapon (or
  # autocast spell), or with a spell cast on the victim from the spellbook.
  def start(attacker, victim, spell = nil)
    refusal = Rules.refusal(attacker, victim) || Rules.single_combat_refusal(attacker, victim)
    refusal ||= if spell
                  Magic.refusal(attacker, victim, spell)
                else
                  combat_style = combat_style_for(attacker)
                  combat_style ? combat_style.refusal(attacker, victim) : UNSUPPORTED_WEAPON
                end
    if refusal
      attacker.send_message refusal
    else
      # clicking the target being fought again searches for a path afresh,
      # as the client does: it is how a player gets round what stopped them
      State.set(attacker, State::CHASE, nil)
      # the same target: the fight goes on, its next attack the one chosen
      attacker.action.cast(spell) unless attacker.start_action(CombatAction.new(attacker, victim, spell))
    end
  end

  # Whether a player fought too recently to log out.
  def logout_locked?(player)
    Rules.logout_locked?(player)
  end

  # --- the fight -------------------------------------------------------------

  # The combat style a character fights with: magic if it autocasts,
  # otherwise its weapon's, or nil if it cannot fight with the weapon.
  def combat_style_for(character)
    return Magic if Autocast.active?(character)

    profile = Weapons.profile_for(character)
    case profile.weapon_class.combat_style
    when :melee then Melee
    when :ranged then Ranged if Ranged.supported?(profile)
    end
  end

  # A character's current level in a skill, with its prayers' boost.
  def level(character, skill)
    (character.skill_set.get_skill(skill).current_level * Prayer.multiplier(character, skill)).floor
  end

  # How well a victim defends against a melee or ranged attack of a type,
  # with its stance (magic.rb has magic's).
  def defence_roll(victim, attack_type)
    Formulas.defence_roll(level(victim, Skill::DEFENCE), defence_boost(victim),
                          Equipment.bonuses_for(victim).defence(attack_type))
  end

  # The Defence boost a character's stance gives it: none while it
  # autocasts, which leaves the staff's stances.
  def defence_boost(character)
    Autocast.active?(character) ? 0 : Weapons.stance_for(character).style.defence_boost
  end

  # Rolls one hit's damage from the attack and defence rolls and the max hit,
  # with a special's outcome if one is given: :roll, the usual accuracy and
  # damage rolls (with its accuracy rolls); :always_hits, a damage roll
  # whatever the accuracy; :all_or_nothing, the max hit or 0.
  def roll_hit(attack_roll, defence_roll, max_hit, special = nil, random = Random)
    case special&.outcome
    when :all_or_nothing then Formulas.roll_all_or_nothing(ALL_OR_NOTHING_CHANCE, max_hit, random)
    when :always_hits then random.rand(0..max_hit)
    else
      chance = Formulas.hit_chance(attack_roll, defence_roll, special ? special.accuracy_rolls : 1)
      Formulas.roll_damage(chance, max_hit, random)
    end
  end

  # The ticks between a character's attacks: its weapon's, less its style's
  # speed bonus (rapid).
  def attack_speed(character)
    Weapons.profile_for(character).speed - Weapons.stance_for(character).style.speed_bonus
  end

  # Where a character stands as another sees it on its turn this tick.
  # Players take their turns in PID order, after NPCs, and move in their own
  # turn: a target whose turn came first has already taken this tick's step.
  def position_seen(target, viewer)
    moved = target.is_a?(Player) ? (viewer.is_a?(Player) and target.pid < viewer.pid) : true
    moved ? target.walking_queue.next_position : target.position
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

  # Performs one attack with a combat style, from a tile (where the attacker
  # stands, or will after this tick's step) at a target on a tile: a special
  # attack if one is switched on and there is the energy for it, otherwise a
  # normal one. Its hits land now or later, as the style says. A spell is
  # cast instead with magic (specials stay switched on for the weapon).
  def attack(attacker, victim, combat_style, from = attacker.position, to = victim.position)
    return Magic.cast(attacker, victim, from, to) if combat_style == Magic

    profile = Weapons.profile_for(attacker)
    stance = Weapons.stance_for(attacker)
    special = Specials.armed(attacker)
    begin_attack(attacker, victim, attack_speed(attacker))

    if special
      Specials.spend(attacker, special)
      Specials.show(attacker, special, victim)
    else
      attacker.play_animation Animation.new(profile.attack_animation(Weapons.stance_index(attacker)))
    end

    if special&.kind == :shove
      shove(attacker, victim)
    else
      shots = combat_style.shots(attacker, special ? special.hits : 1)
      damages = Array.new(shots) do
        Prayer.reduce_damage(victim, combat_style::NAME, combat_style.roll(attacker, victim, stance, special))
      end
      ammo = Ranged.dropped_ammo(attacker) if combat_style == Ranged
      ticks = combat_style.launch(attacker, victim, from, to, special, shots)
      if ticks.zero?
        damages.each do |damage|
          break if dying?(victim)

          dealt = resolve_hit(attacker, victim, damage, stance.style, special)
          Poison.from_weapon(attacker, victim, profile) if dealt.positive?
        end
      else
        Hits.queue(ticks, attacker, victim, damages, stance.style, special, ammo:)
      end
    end
    special&.effect&.call(attacker, victim)
  end

  # Starts an attack, whatever its style: the attack animation's tick, the
  # attacker's next attack that many ticks away, and the attack itself.
  def begin_attack(attacker, victim, speed)
    now = Combat.tick
    State.set(attacker, State::ATTACK_ANIM_TICK, now)
    State.set(attacker, State::NEXT_ATTACK_TICK, now + speed)
    aggress(attacker, victim)
  end

  # One character attacks another: a skull if it is the aggressor, and the
  # fight marked.
  def aggress(attacker, victim)
    Skulls.attacked(attacker, victim)
    mark_hit(attacker, victim)
  end

  # Performs an :instant special (the granite maul) at once, if the player is
  # fighting a target in reach; otherwise it waits for the next attack.
  def instant_special(attacker)
    action = attacker.action
    return unless action.is_a?(CombatAction)

    victim = action.target
    combat_style = combat_style_for(attacker)
    return unless combat_style and combat_style != Magic and can_continue?(attacker, victim)
    return unless combat_style.in_reach?(attacker, attacker.position, victim.position)
    return if Rules.single_combat_refusal(attacker, victim)

    attack(attacker, victim, combat_style)
  end

  # Pushes a victim one tile directly away from the attacker and stuns it.
  # The step is checked against the map like any other, so a wall or an
  # object behind the victim stops the push (the stun still happens).
  def shove(attacker, victim)
    from, to = attacker.position, victim.position
    queue = victim.walking_queue
    queue.clear
    queue.add_step Position.new(to.x + (to.x <=> from.x), to.y + (to.y <=> from.y), to.height)
    stun(victim, STUN_TICKS)
  end

  # Stops a character moving or attacking for a number of ticks, starting
  # with the next one (so a push this tick still happens). The engine holds
  # it still (Character#holdMovement); the fight checks the stun itself.
  def stun(victim, ticks)
    now = Combat.tick
    State.set(victim, State::STUNNED_UNTIL, now + ticks + 1)
    victim.hold_movement(now + 1, now + ticks + 1)
    victim.send_message "You've been stunned!"
  end

  # Records that one character attacked or hit another: for single-way
  # combat and the logout lock (of both).
  def mark_hit(attacker, victim)
    now = Combat.tick
    State.set(attacker, State::LAST_COMBAT_TICK, now)
    State.set(victim, State::LAST_ATTACKER, attacker)
    State.set(victim, State::LAST_HIT_TICK, now)
    State.set(victim, State::LAST_COMBAT_TICK, now)
  end

  # Takes Hitpoints from a character on behalf of another (or of nobody: nil)
  # and gives that one the credit, does whatever else the damage brings (the
  # block, given the damage dealt), and starts the character's death if those
  # were its last. All damage is dealt here, because the last two must never
  # come apart: whatever goes wrong in between, nobody is left without
  # Hitpoints and yet not dying, which is no way to live. Returns the damage
  # dealt.
  def hurt(victim, source, damage, type = nil)
    dealt = type ? victim.damage(damage, type) : victim.damage(damage)
    safely('what a hit brings', victim) do
      Credit.add(victim, source, dealt)
      yield dealt if block_given?
    end
    kill(victim, source) if victim.dead?
    dealt
  end

  # Lands a hit, whatever combat style dealt it and however long it took:
  # the damage, prayers that act on hits (Smite, Redemption), the special's
  # effect on a hit, the victim's block animation, experience, and then
  # death or retaliation. An attacker who has since logged out gains nothing
  # and gets no retaliation, but the hit still counts. Returns the damage
  # dealt.
  def resolve_hit(attacker, victim, damage, style, special = nil)
    dealt = hurt(victim, attacker, damage) do |damage_dealt|
      mark_hit(attacker, victim)
      Prayer.on_hit(attacker, victim, damage_dealt)
      special&.on_hit&.call(attacker, victim, damage_dealt)

      # an attack animation this tick takes priority over blocking
      unless State.get(victim, State::ATTACK_ANIM_TICK) == Combat.tick
        victim.play_animation Animation.new(block_animation(victim))
      end

      award_experience(attacker, style, damage_dealt) if attacker.active?
      attacker.stop_action if victim.dead? and fighting?(attacker, victim)
    end
    retaliate(victim, attacker) if attacker.active? and not dying?(attacker) and not victim.dead?
    dealt
  end

  # Lands an attack that leaves no hit splat (a spell that splashed, or one
  # that deals no damage): it still counts as an attack, for single-way
  # combat and the logout lock, and the victim fights back.
  def resolve_unharmed(attacker, victim)
    mark_hit(attacker, victim)
    retaliate(victim, attacker) if attacker.active? and not dying?(attacker)
  end

  # Whether a character is fighting a particular target.
  def fighting?(character, target)
    action = character.action
    action.is_a?(CombatAction) and action.target == target
  end

  # The animation a character blocks with: a shield's if it holds one,
  # otherwise its weapon's.
  def block_animation(character)
    shield = character.equipment.get(EquipmentConstants::SHIELD)
    if shield and shield?(shield.id)
      SHIELD_BLOCK_ANIMATION
    else
      Weapons.profile_for(character).block_animation
    end
  end

  # Whether an item in the shield slot is a shield (blocks with 1156).
  def shield?(item_id)
    return @shields[item_id] if @shields.key?(item_id)

    @shields[item_id] = SHIELD_NAMES.match?(ItemDefinition.for_id(item_id).name.to_s.downcase)
  end

  def award_experience(attacker, style, dealt)
    return if dealt <= 0

    skills = attacker.skill_set
    trained = style.trained_skills
    trained.each { |id| skills.add_experience(id, dealt * style.experience_rate / trained.size) }
    skills.add_experience(Skill::HITPOINTS, dealt * HITPOINTS_EXPERIENCE_PER_DAMAGE)
  end

  # An idle victim with auto retaliate on fights back, unless it is busy
  # (teleporting away) or may not from where it is (a hit already in the air
  # when it left the Wilderness).
  def retaliate(victim, attacker)
    return if not auto_retaliate?(victim) or victim.busy?
    return unless victim.action.nil? and victim.walking_queue.size.zero?
    return if Rules.place_refusal(victim, attacker)

    victim.start_action CombatAction.new(victim, attacker)
  end
end

on :login do |player|
  # a player who was dying when the server stopped comes back respawned, with
  # their items: they never landed
  Combat.respawn(player) if player.dead?
end

# Closing the client is no way out of a fight: the player stays in the world,
# fighting back, until they could have logged out.
on :logout do |player|
  not Combat.logout_locked?(player)
end

on :player_option, Combat::ATTACK_OPTION do |player, target|
  Combat.start(player, target)
end
