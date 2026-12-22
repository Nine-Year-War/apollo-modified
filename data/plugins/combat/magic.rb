# The magic combat style: spells cast on a player from the spellbook, or
# autocast with a staff (autocast.rb). The spells themselves, their runes and
# what casting needs are the magic plugin's (::Magic; inside module Combat,
# plain Magic is this module).
#
# It answers the CombatAction as melee and ranged do (see melee.rb), but
# casts in place of a weapon's attack:
#
# - Reach: up to RANGE tiles the long way, in the line of sight, as ranged.
# - What it needs: the spellbook, levels, staff and runes (::Magic.refusal),
#   checked before every cast, so a fight stops when the runes run out. Some
#   spells refuse a target: Crumble Undead hits only the undead, a curse a
#   stat not lowered already, Tele Block a player not already blocked.
# - Every spell takes SPEED ticks, whatever the staff. The runes are used up
#   and the spell's experience given as it is cast, hit or miss.
# - Accuracy: the Magic level and magic attack bonus, against the target's
#   magic defence: for a player, 70% of its Magic level and 30% of its
#   Defence (with its stance's boost), and its magic defence bonus. A spell
#   that misses splashes: no damage, no hit splat, no effect, a splash on
#   the target.
# - Damage: 0 to the spell's max hit (Magic Dart's grows with the Magic
#   level, chaos gauntlets add 3 to bolts, Charge and a god's cape raise its
#   spell), cut by Protect from Magic.
# - Timing: the missile leaves on the spell's release cycle and flies 5
#   cycles a tile; the hit lands on the first tick after it arrives, as an
#   arrow's does (2 ticks next to the target, 3 up to 7 tiles away, 4
#   beyond). Bursts, barrages and god spells have no missile but land as if
#   one flew. The impact graphic plays on the cycle it arrives (hits.rb).
# - Effects, when the spell hits: freezing (binds, ice: Character's
#   movement hold, halved by Protect from Magic, then FREEZE_IMMUNITY_TICKS
#   before the next), lowering a stat not already lowered (curses, shadow,
#   god spells), draining prayer, healing the caster (blood), poisoning
#   (smoke, sometimes: poison.rb) and Tele Block (5 minutes, halved by
#   Protect from Magic).
#
# In multi-way combat a burst or barrage also hits those on the tiles round
# its target, AREA_SPELL_TARGETS in all, each with its own accuracy and
# damage rolls, its own effect and its own experience for the damage: so one
# Ice Barrage can freeze a crowd. It is still one cast, with one set of runes.
# Anyone the caster may not attack there is left out (Rules.others_near).

require 'java'
java_import 'org.apollo.game.model.Animation'
java_import 'org.apollo.game.model.EquipmentConstants'
java_import 'org.apollo.game.model.Graphic'
java_import 'org.apollo.game.model.Player'
java_import 'org.apollo.game.model.Projectile'
java_import 'org.apollo.game.model.Skill'
java_import 'org.apollo.game.scheduling.ScheduledTask'

module Combat
  module Magic
    NAME = :magic

    # How far spells reach, and the ticks a cast takes.
    RANGE = 10
    SPEED = 5

    # A player defends against magic with these shares of its Magic and
    # Defence levels.
    MAGIC_SHARE = 0.7
    DEFENCE_SHARE = 0.3

    # Missiles fly 5 cycles a tile, chest to chest unless the spell says, and
    # the client draws them with this pitch and offset.
    PER_TILE = 5
    PITCH = 16
    OFFSET = 64

    SPLASH = [85, 100].freeze

    CHAOS_GAUNTLETS = 777
    GAUNTLETS_BOLT_BONUS = 3

    UNDEAD_ONLY = 'This spell only affects skeletons, zombies, ghosts and shades.'
    ALREADY_LOWERED = "Your foe's %s has already been weakened."
    ALREADY_BLOCKED = 'That player is already affected by this spell.'
    FROZEN = 'You have been frozen!'
    HELD = 'A magical force stops you from moving.'
    TELEBLOCKED = 'A teleport block has been cast on you!'
    CHARGED = 'You feel charged with magic power.'
    ALREADY_CHARGED = 'You are already charged with magic power.'
    CHARGE_FADED = 'Your magical charge fades away.'

    # What travels with a spell's hit until it lands: the spell, whether it
    # hit, and the graphic shown as it lands (its impact, or the splash).
    Cast = Data.define(:spell, :hit, :impact)

    # Each spell's flight, worked out once.
    FLIGHTS = ::Magic::Spells::ALL.to_h do |spell|
      start_height, end_height = spell.missile ? [spell.missile.start_height, spell.missile.end_height] : [0, 0]
      [spell.key, Flight.new(start_height:, end_height:, delay: spell.release, per_tile: PER_TILE, pitch: PITCH,
                             offset: OFFSET)]
    end.freeze

    STYLE = Styles.find('magic')

    # Where the accuracy and damage rolls come from: Random, or a stand-in
    # that tests set.
    @random = Random

    class << self
      attr_accessor :random
    end

    module_function

    # The spell a character casts next: the one chosen to cast at its target,
    # or the one it autocasts; nil if neither.
    def spell(character)
      action = character.action
      (action.spell if action.is_a?(CombatAction)) || Autocast.spell(character)
    end

    def in_reach?(_attacker, from, to)
      return false unless from.height == to.height

      distance = Ranged.distance(from, to)
      return false if distance.zero? or distance > RANGE

      World.world.collision_map.has_line_of_sight(from.x, from.y, from.height, to.x, to.y)
    end

    def approach(attacker, target_position)
      Chase.towards(attacker, target_position)
    end

    # Why a character cannot cast a spell (by default, its next) at a
    # victim, or nil if it can.
    def refusal(attacker, victim = nil, spell = spell(attacker))
      return UNSUPPORTED_WEAPON if spell.nil?
      return UNDEAD_ONLY if spell.targets == :undead and (victim.nil? or victim.is_a?(Player))

      ::Magic.refusal(attacker, spell) || (victim && target_refusal(spell, victim))
    end

    # Why a spell would be wasted on a victim, or nil.
    def target_refusal(spell, victim)
      kind, skill = spell.effect
      if spell.family == :curse and lowered?(victim, skill)
        format(ALREADY_LOWERED, Skill.get_name(skill).downcase)
      elsif kind == :teleblock and teleblocked?(victim)
        ALREADY_BLOCKED
      end
    end

    def shots(_attacker, _wanted)
      1
    end

    # The most damage a character's spell (by default, its next) can deal,
    # 0 for one that deals none.
    def max_hit(character, spell = spell(character))
      return 0 if spell.nil? or not spell.damaging?
      return ::Magic::Spells::CHARGED_GOD_MAX_HIT if spell.god_cape and charged?(character) and
                                                     wearing?(character, EquipmentConstants::CAPE, spell.god_cape)

      max_hit = spell.max_hit
      max_hit = max_hit.call(character.skill_set.get_skill(Skill::MAGIC).current_level) if max_hit.respond_to?(:call)
      if spell.family == :bolt and wearing?(character, EquipmentConstants::HANDS, CHAOS_GAUNTLETS)
        max_hit += GAUNTLETS_BOLT_BONUS
      end
      max_hit
    end

    # How well a character's spells aim.
    def attack_roll(attacker)
      Formulas.attack_roll(Combat.level(attacker, Skill::MAGIC), 0, Equipment.bonuses_for(attacker).magic)
    end

    # How well a victim defends against spells: a blend of its Magic and
    # Defence levels.
    def defence_roll(victim)
      magic = Combat.level(victim, Skill::MAGIC)
      defence = Combat.level(victim, Skill::DEFENCE) + Combat.defence_boost(victim)
      Formulas.defence_roll((MAGIC_SHARE * magic + DEFENCE_SHARE * defence).floor, 0,
                            Equipment.bonuses_for(victim).defence_magic)
    end

    # Whether a spell cast by an attacker hits a victim. A spell cast at
    # several works its attack roll out once.
    def hits?(attacker, victim, random = Random, attack_roll = attack_roll(attacker))
      random.rand < Formulas.hit_chance(attack_roll, defence_roll(victim))
    end

    # Casts an attacker's spell at a victim, from a tile at a tile: the
    # animation and graphics, the runes and the spell's experience, the
    # accuracy and damage rolls, the missile, and the hit queued to land
    # when it arrives, on the victim and any others the spell catches.
    # Casting stops the caster where this tick's step (if it is casting on
    # arrival) takes it.
    def cast(attacker, victim, from, to, random = Magic.random)
      spell = spell(attacker)
      attacker.walking_queue.stop_after_next_move
      Combat.begin_attack(attacker, victim, SPEED)
      ::Magic.use_runes(attacker, spell)
      attacker.play_animation Animation.new(spell.animation)
      attacker.play_graphic Graphic.new(spell.cast_graphic[0], 0, spell.cast_graphic[1]) if spell.cast_graphic
      attacker.skill_set.add_experience(Skill::MAGIC, spell.experience)

      flight = FLIGHTS.fetch(spell.key)
      arrival = flight.arrival(Ranged.distance(from, to))
      if spell.missile
        World.world.send_projectile(attacker, Projectile.new(from, to, victim, spell.missile.graphic,
                                                             flight.start_height, flight.end_height, flight.delay,
                                                             arrival, flight.pitch, flight.offset))
      end

      attack_roll = attack_roll(attacker)
      highest = max_hit(attacker, spell)
      strike(attacker, victim, spell, attack_roll, highest, arrival, random)
      return unless spell.area?

      Rules.others_near(attacker, victim, AREA_SPELL_TARGETS - 1).each do |other|
        Combat.aggress(attacker, other)
        strike(attacker, other, spell, attack_roll, highest, arrival, random)
      end
    end

    # Rolls a spell's accuracy and damage against one victim, and queues its
    # hit to land when the spell arrives (a client cycle).
    def strike(attacker, victim, spell, attack_roll, highest, arrival, random)
      hit = hits?(attacker, victim, random, attack_roll)
      damages = []
      damages << Prayer.reduce_damage(victim, NAME, random.rand(0..highest)) if hit and spell.damaging?

      ticks = Ranged.ticks_until(arrival)
      id, height = hit ? spell.impact : SPLASH
      # shown on the tick before it lands (see hits.rb), on the arrival cycle
      impact = Graphic.new(id, arrival - Ranged::CYCLES_PER_TICK * (ticks - 1), height)
      Hits.queue(ticks, attacker, victim, damages, STYLE, nil, Cast.new(spell:, hit:, impact:))
    end

    # Plays a spell's impact (or splash) on its victim, unless the victim has
    # gone.
    def show_impact(pending)
      victim = pending.victim
      victim.play_graphic pending.cast.impact if victim.active? and not Combat.dying?(victim)
    end

    # Lands a spell: a splash leaves no mark; a hit deals its damage (if it
    # deals any) and then its effect. Either way the victim was attacked.
    def land(pending)
      attacker, victim, cast = pending.attacker, pending.victim, pending.cast
      return Combat.resolve_unharmed(attacker, victim) unless cast.hit

      spell = cast.spell
      if spell.damaging?
        dealt = Combat.resolve_hit(attacker, victim, pending.damages.first, pending.style)
        affect(spell.effect, attacker, victim, dealt)
      else
        affect(spell.effect, attacker, victim, 0)
        Combat.resolve_unharmed(attacker, victim)
      end
    end

    # What a spell that hit does besides damage (see magic/spells.rb). Only
    # healing the caster still happens if the hit killed.
    def affect(effect, attacker, victim, dealt)
      return if effect.nil?

      kind, *args = effect
      return heal(attacker, (dealt * args[0]).floor) if kind == :heal
      return if Combat.dying?(victim)

      case kind
      when :freeze then freeze(victim, args[0])
      when :lower then lower(victim, args[0], args[1])
      when :drain_prayer then drain_prayer(victim, args[0])
      when :teleblock then teleblock(victim, args[0])
      when :poison then Poison.roll(attacker, victim, args[0], SPELL_POISON_CHANCE)
      else raise ArgumentError, "unknown spell effect #{kind}"
      end
    end

    # Holds a victim still for some ticks (half with Protect from Magic),
    # unless it is frozen already or has only just thawed.
    def freeze(victim, ticks)
      now = Combat.tick
      return if now < State.get(victim, State::FROZEN_UNTIL, -FREEZE_IMMUNITY_TICKS) + FREEZE_IMMUNITY_TICKS

      ticks /= 2 if Prayer.protection(victim) == NAME
      State.set(victim, State::FROZEN_UNTIL, now + ticks)
      victim.hold_movement(now, now + ticks)
      victim.send_message FROZEN
    end

    # Lets a victim move again, its freeze broken. It can be frozen again at
    # once.
    def thaw(victim)
      return unless frozen?(victim)

      victim.remove_attribute(State::FROZEN_UNTIL)
      victim.release_movement
    end

    # Whether a character is held still by a spell.
    def frozen?(character)
      Combat.tick < State.get(character, State::FROZEN_UNTIL, 0)
    end

    # Whether a stat of a character is below its level.
    def lowered?(character, skill)
      stat = character.skill_set.get_skill(skill)
      stat.current_level < stat.maximum_level
    end

    # Lowers a stat not lowered already by a share of its level (at least 1).
    def lower(victim, skill, fraction)
      return if lowered?(victim, skill)

      stat = victim.skill_set.get_skill(skill)
      Specials.set_level(victim, skill, stat.current_level - (stat.maximum_level * fraction).ceil)
    end

    def drain_prayer(victim, points)
      return unless victim.is_a?(Player)

      left = [Prayer.points(victim) - points, 0].max
      Prayer.set_points(victim, left)
      Prayer.run_out(victim) if left.zero?
    end

    # Heals a caster, up to its full Hitpoints.
    def heal(attacker, amount)
      return unless amount.positive? and attacker.active? and not Combat.dying?(attacker)

      skills = attacker.skill_set
      hitpoints = skills.get_skill(Skill::HITPOINTS)
      healed = [hitpoints.current_level + amount, hitpoints.maximum_level].min
      skills.set_skill(Skill::HITPOINTS, Skill.new(hitpoints.experience, healed, hitpoints.maximum_level))
    end

    # Blocks a victim from teleporting for some ticks (half with Protect
    # from Magic). Teleports are told of it below.
    def teleblock(victim, ticks)
      return if teleblocked?(victim)

      ticks /= 2 if Prayer.protection(victim) == NAME
      State.set(victim, State::TELEBLOCKED_UNTIL, Combat.tick + ticks)
      victim.send_message TELEBLOCKED
    end

    def teleblocked?(character)
      Combat.tick < State.get(character, State::TELEBLOCKED_UNTIL, 0)
    end

    def charged?(character)
      Combat.tick < State.get(character, State::CHARGED_UNTIL, 0)
    end

    # Whether a character wears an item in an equipment slot.
    def wearing?(character, slot, id)
      character.equipment.get(slot)&.id == id
    end

    # Casts Charge, on the caster: for a while, god spells cast wearing the
    # god's cape hit harder.
    def charge(player)
      spell = ::Magic::Spells::CHARGE
      return if Combat.dying?(player)

      refusal = charged?(player) ? ALREADY_CHARGED : ::Magic.refusal(player, spell)
      return player.send_message(refusal) if refusal

      ::Magic.use_runes(player, spell)
      player.play_animation Animation.new(spell.animation)
      player.play_graphic Graphic.new(spell.cast_graphic[0], 0, spell.cast_graphic[1])
      player.skill_set.add_experience(Skill::MAGIC, spell.experience)
      ends = Combat.tick + ::Magic::Spells::CHARGE_TICKS
      State.set(player, State::CHARGED_UNTIL, ends)
      player.send_message CHARGED
      World.world.schedule(ChargeFade.new(player, ends))
    end

    # Tells a player when their Charge has worn off, unless it was renewed
    # or ended (by death) in the meantime.
    class ChargeFade < ScheduledTask
      def initialize(player, ends)
        super(::Magic::Spells::CHARGE_TICKS, false)
        @player = player
        @ends = ends
      end

      def execute
        stop
        @player.send_message CHARGE_FADED if @player.active? and State.get(@player, State::CHARGED_UNTIL) == @ends
      end
    end
  end

  # Whether a character may not teleport.
  def self.teleblocked?(character)
    Magic.teleblocked?(character)
  end

  # Fights and teleports: a Tele Block stops one, however it is done, and
  # getting away by one breaks a freeze.
  ::Magic::Teleports.refuse { |player| Magic::TELEBLOCKED if teleblocked?(player) }
  ::Magic::Teleports.arrived { |player| Magic.thaw(player) }
end

# A spell from the spellbook cast on a player: the client sends the spell's
# button. Other spells cast on players (Teleother) are the magic plugin's.
on :event, :magic_on_player do |ctx, player, event|
  target = World.world.player_repository.get(event.index)
  spell = Magic::Spells.for_button(event.spell_id)
  Combat.start(player, target, spell) if spell and target and target != player
end

on :event, :button do |ctx, player, event|
  Combat::Magic.charge(player) if event.interface_id == Magic::Spells::CHARGE.button
end

# Clicking to walk whilst frozen: the engine keeps the player still.
on :event, :walk do |ctx, player, event|
  player.send_message Combat::Magic::HELD if Combat::Magic.frozen?(player)
end
