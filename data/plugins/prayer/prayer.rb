# Praying: switching prayers on and off, their drain, and what they do in a
# fight.
#
# A player's active prayers are a set of bits (Definition#bit) in a player
# attribute; their points are the current Prayer level. Prayers are not
# saved: a player logs in with none on.
#
# Drain is the game's: every tick a player prays, their drain counter grows
# by the drain rates of their active prayers, and each time it passes their
# drain resistance (60, plus 2 per point of prayer bonus) a point goes and the
# counter drops by the resistance. Switching a prayer on and off within a
# tick costs nothing. At 0 points every prayer goes out.
#
# The drain runs as one task for every praying player, not a task each, and
# touches only those praying.
#
# The combat plugin asks:
#
#   Prayer.multiplier(character, skill)        - its level multiplier
#   Prayer.reduce_damage(victim, style, dmg)   - a protection prayer's cut
#   Prayer.active?(character, key)             - e.g. :rapid_heal
#   Prayer.on_hit(attacker, victim, dealt)     - Smite and Redemption
#   Prayer.retribution(victim)                 - on death, Retribution's hit
#   Prayer.deactivate_all(character)           - on death
#
# Smite drains a quarter of the damage dealt from the victim's points.
# Redemption, when a hit leaves its player alive under a tenth of their
# Hitpoints, heals a quarter of their Prayer level and uses up every point.
# Retribution, when its player dies, hits those next to them for up to a
# quarter of their Prayer level.
#
# The prayer bonus comes from the combat plugin's equipment bonuses, when it
# is loaded.

require 'java'
java_import 'org.apollo.game.event.impl.ConfigEvent'
java_import 'org.apollo.game.model.Graphic'
java_import 'org.apollo.game.model.Player'
java_import 'org.apollo.game.model.Skill'

module Prayer
  # The player attributes holding the active prayers' bits and the drain
  # counter.
  ACTIVE = 'prayer.active'
  DRAIN_COUNTER = 'prayer.drain'

  # Drain resistance with no prayer bonus, and how much each point of bonus
  # adds.
  BASE_RESISTANCE = 60
  RESISTANCE_PER_BONUS = 2

  # How much of a hit a protection prayer lets through when another player
  # deals it.
  PVP_PROTECTION = 0.6

  # Smite drains a point for every SMITE_DIVISOR damage dealt.
  SMITE_DIVISOR = 4

  # Redemption: the share of Hitpoints under which it works, the share of
  # the Prayer level it heals, and its graphic.
  REDEMPTION_THRESHOLD = 0.1
  REDEMPTION_HEAL = 0.25
  REDEMPTION_GRAPHIC = 436

  # Retribution: the share of the Prayer level it can hit, and its graphic.
  RETRIBUTION_DAMAGE = 0.25
  RETRIBUTION_GRAPHIC = 437

  LEVEL_TOO_LOW = 'You need a Prayer level of %d to use %s.'
  NO_POINTS = 'You need to recharge your Prayer at an altar.'
  RAN_OUT = 'You have run out of Prayer points, you can recharge at an altar.'

  # The players with a prayer on, for the drain.
  @praying = {}.compare_by_identity

  # What each set of prayers seen does, worked out once: its total drain
  # rate, its level multipliers by skill, and what it protects against. The
  # combat formulas ask several times an attack, so this is a lookup.
  @drain_rates = {}
  @multipliers = {}
  @protections = {}

  module_function

  # The bits of a character's active prayers (0 for none).
  def active_bits(character)
    character.get_attribute(ACTIVE) || 0
  end

  # Whether a prayer (a key such as :protect_from_melee) is on.
  def active?(character, key)
    active_bits(character) & BY_KEY.fetch(key).bit != 0
  end

  # The prayers a character has on.
  def active(character)
    in_set(active_bits(character))
  end

  # What a character's prayers multiply a skill's level by in combat.
  def multiplier(character, skill)
    bits = active_bits(character) & BOOSTING
    return 1.0 if bits.zero?

    (@multipliers[bits] ||= in_set(bits).reduce({}) { |boosts, prayer| boosts.merge(prayer.boosts) }.freeze)
      .fetch(skill, 1.0)
  end

  # The combat style a character's protection prayer is against, or nil.
  def protection(character)
    bits = active_bits(character) & PROTECTING
    return nil if bits.zero?

    @protections[bits] ||= in_set(bits).first.protects
  end

  # The prayers in a set of bits.
  def in_set(bits)
    BOOK.select { |prayer| bits & prayer.bit != 0 }
  end

  # The damage a hit of a combat style deals to a victim after its
  # protection prayer: a player's protects against PVP_PROTECTION of it.
  def reduce_damage(victim, combat_style, damage)
    return damage unless protection(victim) == combat_style

    victim.is_a?(Player) ? (damage * PVP_PROTECTION).floor : 0
  end

  # A hit has landed: Smite (the attacker's) and Redemption (the victim's).
  def on_hit(attacker, victim, dealt)
    smite(attacker, victim, dealt)
    redeem(victim) if dealt.positive?
  end

  # Drains a victim's points by a quarter of the damage dealt, if the
  # attacker prays Smite.
  def smite(attacker, victim, dealt)
    return unless dealt >= SMITE_DIVISOR and victim.is_a?(Player) and active?(attacker, :smite)

    points = [points(victim) - dealt / SMITE_DIVISOR, 0].max
    set_points(victim, points)
    run_out(victim) if points.zero?
  end

  # Heals a player a hit has left alive under a tenth of their Hitpoints, if
  # they pray Redemption, at the cost of every point. A hit of 0 does not
  # count.
  def redeem(victim)
    return unless victim.is_a?(Player) and active?(victim, :redemption)

    skills = victim.skill_set
    hitpoints = skills.get_skill(Skill::HITPOINTS)
    current = hitpoints.current_level
    return if current.zero? or current >= hitpoints.maximum_level * REDEMPTION_THRESHOLD

    heal = (skills.get_skill(Skill::PRAYER).maximum_level * REDEMPTION_HEAL).floor
    skills.set_skill(Skill::HITPOINTS, Skill.new(hitpoints.experience, [current + heal, hitpoints.maximum_level].min,
                                                 hitpoints.maximum_level))
    set_points(victim, 0)
    deactivate_all(victim)
    victim.play_graphic Graphic.new(REDEMPTION_GRAPHIC)
  end

  # A character has died: if it prays Retribution, shows it and returns the
  # most it can hit those next to it; otherwise nil.
  def retribution(victim)
    return nil unless active?(victim, :retribution)

    victim.play_graphic Graphic.new(RETRIBUTION_GRAPHIC)
    (victim.skill_set.get_skill(Skill::PRAYER).maximum_level * RETRIBUTION_DAMAGE).floor
  end

  def points(player)
    player.skill_set.get_skill(Skill::PRAYER).current_level
  end

  def set_points(player, points)
    skills = player.skill_set
    skill = skills.get_skill(Skill::PRAYER)
    skills.set_skill(Skill::PRAYER, Skill.new(skill.experience, points, skill.maximum_level))
  end

  # A prayer's button was clicked: the client has lit or dimmed it already.
  def clicked(player, prayer)
    if active_bits(player) & prayer.bit != 0
      deactivate(player, prayer)
    else
      refusal = refusal(player, prayer)
      if refusal
        player.send_message refusal if refusal.is_a?(String)
        player.send ConfigEvent.new(prayer.config, 0)
      else
        activate(player, prayer)
      end
    end
  end

  # Why a player may not switch a prayer on, or nil if they may (true for a
  # reason not worth a message, such as dying).
  def refusal(player, prayer)
    return true if defined?(Combat) and Combat.dying?(player)

    if player.skill_set.get_skill(Skill::PRAYER).maximum_level < prayer.level
      format(LEVEL_TOO_LOW, prayer.level, prayer.name)
    elsif points(player).zero?
      NO_POINTS
    end
  end

  # Switches a prayer on, and every other prayer of its group off.
  def activate(player, prayer)
    bits = active_bits(player)
    if prayer.group
      BOOK.each do |other|
        next unless other.group == prayer.group and other != prayer and bits & other.bit != 0

        bits &= ~other.bit
        player.send ConfigEvent.new(other.config, 0)
      end
    end
    set_bits(player, bits | prayer.bit)
    player.send ConfigEvent.new(prayer.config, 1)
  end

  def deactivate(player, prayer)
    set_bits(player, active_bits(player) & ~prayer.bit)
    player.send ConfigEvent.new(prayer.config, 0)
  end

  # Switches every prayer off.
  def deactivate_all(character)
    bits = active_bits(character)
    return if bits.zero?

    if character.is_a?(Player)
      BOOK.each { |prayer| character.send ConfigEvent.new(prayer.config, 0) if bits & prayer.bit != 0 }
    end
    set_bits(character, 0)
  end

  # Records the active prayers, keeps the drain list, the head icon and what
  # recovers rapidly in step.
  def set_bits(character, bits)
    character.set_attribute(ACTIVE, bits)
    if bits.zero?
      @praying.delete(character)
      character.remove_attribute(DRAIN_COUNTER)
    else
      @praying[character] = true
    end
    icon = BOOK.find { |prayer| bits & prayer.bit != 0 and prayer.icon }&.icon
    character.prayer_icon = icon || Player::NO_PRAYER_ICON if character.is_a?(Player)
    set_rapid_recovery(character, bits)
  end

  # Tells the engine, which heals players and restores their skills, what
  # recovers rapidly: Hitpoints under Rapid Heal, and every other skill under
  # Rapid Restore.
  def set_rapid_recovery(character, bits)
    heal, restore = %i[rapid_heal rapid_restore].map { |key| bits & BY_KEY.fetch(key).bit != 0 }
    skills = character.skill_set
    (0...skills.size).each { |id| skills.set_rapid_recovery(id, id == Skill::HITPOINTS ? heal : restore) }
  end

  # The total drain rate of a set of prayers.
  def drain_rate(bits)
    @drain_rates[bits] ||= in_set(bits).sum(&:drain)
  end

  # A player's drain resistance, from their prayer bonus.
  def resistance(player)
    bonus = defined?(Combat::Equipment) ? Combat::Equipment.bonuses_for(player).prayer : 0
    [BASE_RESISTANCE + RESISTANCE_PER_BONUS * bonus, 1].max
  end

  # Drains a praying player for a tick.
  def drain(player)
    bits = active_bits(player)
    return if bits.zero?

    resistance = resistance(player)
    counter = (player.get_attribute(DRAIN_COUNTER) || 0) + drain_rate(bits)
    drained = 0
    while counter > resistance
      counter -= resistance
      drained += 1
    end
    player.set_attribute(DRAIN_COUNTER, counter)
    return if drained.zero?

    points = [points(player) - drained, 0].max
    set_points(player, points)
    run_out(player) if points.zero?
  end

  # Puts out a player's prayers when their points are gone.
  def run_out(player)
    return if active_bits(player).zero?

    deactivate_all(player)
    player.send_message RAN_OUT
  end

  # Drains every praying player, and forgets those who have logged out. Each
  # player's drain is guarded, so that one going wrong is not everyone's.
  def drain_all
    @praying.keys.each do |player|
      if player.active?
        safely('draining prayer', player) { drain(player) }
      else
        @praying.delete(player)
      end
    end
  end

  # The number of players praying.
  def praying
    @praying.size
  end
end

on :login do |player|
  # the client may still show prayers from before; none are on
  Prayer::BOOK.each { |prayer| player.send ConfigEvent.new(prayer.config, 0) }
end

on :event, :button do |ctx, player, event|
  prayer = Prayer::BY_BUTTON[event.interface_id]
  Prayer.clicked(player, prayer) if prayer
end

schedule(1) { |task| safely('draining prayer') { Prayer.drain_all } }
