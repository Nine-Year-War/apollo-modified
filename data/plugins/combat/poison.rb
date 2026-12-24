# Poison: hurts whoever has it every so often, less and less, until it wears
# off, they are cured or it kills them.
#
# One number says how poisoned a character is (State::POISON), as in the game
# itself. Every POISON_TICKS it deals a fifth of the number, rounded up, and
# the number goes down by one, so poison that starts at 6 hits for 6 five
# times, then for 5 five times, down to 1. Below zero the number counts how
# many of those periods the character is still immune for: what an antipoison
# gives. The number is saved with the player.
#
# Anything can poison: weapons and ammo (by the mark after their names) and
# smoke spells do, and so can a monster, a trap or a minigame:
#
#   Combat::Poison.inflict(victim, 6, attacker) # the first hit, and whose it is
#   Combat::Poison.inflict(player, 2)           # nobody's
#   Combat::Poison.cure(player)
#   Combat::Poison.protect(player, 5)           # cured, and immune for 5 periods
#
# Stronger poison takes over from weaker; weaker does nothing. Whoever
# poisoned a player gets the credit for what it does, if they are online, so
# a kill by poison is theirs like any other. Being hurt by poison is not being
# in a fight: it starts none, and stops nobody logging out.
#
# Like hits in flight, those due wait in one queue, keyed by the tick, so a
# tick costs only those it hurts, however many are poisoned.

require 'java'
java_import 'org.apollo.game.model.Player'
java_import 'org.apollo.game.scheduling.ScheduledTask'
java_import 'org.apollo.game.sync.block.HitBlock'

module Combat
  module Poison
    POISONED = 'You have been poisoned!'
    WORN_OFF = 'The poison has worn off.'
    IMMUNITY_OVER = 'Your resistance to poison has worn off.'

    # Hurts the poisoned who are due, each tick.
    class Ticker < ScheduledTask
      def initialize
        super(1, true)
      end

      def execute
        safely('poison') { Poison.pulse } # a task that raises never runs again
      end
    end

    # Those poisoned or immune, by the tick each is next due.
    @due = {}

    # Where the rolls for being poisoned come from: Random, or a stand-in
    # that tests set.
    @random = Random

    class << self
      attr_accessor :random
    end

    module_function

    # Poisons a character, unless it is immune or poisoned as badly already.
    # The damage is the first hit's; the source is who gets the credit, or nil.
    # Returns whether it did.
    def inflict(victim, damage, source = nil)
      return false if not victim.active? or Combat.dying?(victim)

      strength = damage * POISON_HITS_PER_DAMAGE
      current = level(victim)
      return false if current.negative? or strength <= current

      State.set(victim, State::POISON, strength)
      # by name: whoever it is may log out long before the poison wears off
      State.set(victim, State::POISONER, source.is_a?(Player) ? source.name : nil)
      if current.zero?
        wait(victim)
        victim.send_message POISONED
      end
      true
    end

    # Poisons a character with a chance.
    def roll(attacker, victim, damage, chance)
      inflict(victim, damage, attacker) if damage and @random.rand < chance
    end

    # A hit with a melee weapon did damage: it poisons if the weapon does.
    def from_weapon(attacker, victim, profile)
      roll(attacker, victim, MELEE_POISON[profile.poison], MELEE_POISON_CHANCE) if profile.poison
    end

    # A shot did damage: it poisons if what was fired (an item id, or nil)
    # does.
    def from_ammo(attacker, victim, item_id)
      mark = Ammo::POISON[item_id]
      roll(attacker, victim, RANGED_POISON[mark], RANGED_POISON_CHANCE) if mark
    end

    def poisoned?(character)
      level(character).positive?
    end

    def immune?(character)
      level(character).negative?
    end

    # Cures a character. Any immunity it has stays.
    def cure(character)
      clear(character) if poisoned?(character)
    end

    # Cures a character and makes it immune for some periods of POISON_TICKS,
    # unless it is immune for longer already.
    def protect(character, periods)
      cure(character)
      waiting = immune?(character)
      return unless -periods < level(character)

      State.set(character, State::POISON, -periods)
      wait(character) unless waiting
    end

    # Picks up a player's poison, or immunity, where they left it when they
    # last logged out. Logging in takes a period off an immunity, so it cannot
    # be made to last by logging out before each one ends.
    def resume(player)
      State.set(player, State::POISON, level(player) + 1) if immune?(player)
      level(player).zero? ? clear(player) : wait(player)
    end

    # Hurts everyone due on a tick (by default this one).
    def pulse(tick = Combat.tick)
      @due.delete(tick)&.each do |character|
        # not one who has left, or been cured since (and perhaps poisoned
        # again, to be hurt on another tick)
        next unless character.active? and State.get(character, State::POISON_TICK) == tick

        safely('poison', character) { act(character) }
      end
    end

    # Does what a character's poison, or immunity, does once a period. When it
    # is next due is settled first: whatever goes wrong with this time, there
    # is a next one.
    def act(character)
      return if Combat.dying?(character) # respawning cures it

      level = level(character)
      left = level - (level <=> 0)
      name = State.get(character, State::POISONER)
      if left.zero?
        clear(character)
      else
        State.set(character, State::POISON, left)
        wait(character)
      end

      if level.positive?
        hurt(character, (level + POISON_HITS_PER_DAMAGE - 1) / POISON_HITS_PER_DAMAGE, name)
        return if Combat.dying?(character)
      end
      character.send_message level.positive? ? WORN_OFF : IMMUNITY_OVER if left.zero?
    end

    # Deals poison's damage, to the credit of whoever poisoned the character:
    # the player with a name, if they are still about.
    def hurt(character, damage, name)
      poisoner = name && World.world.get_player(name)
      Combat.hurt(character, poisoner, damage, HitBlock::TYPE_POISON) { Prayer.redeem(character) }
    end

    # How poisoned a character is: above 0 poisoned, below 0 immune.
    def level(character)
      State.get(character, State::POISON, 0)
    end

    # Puts a character down to be seen to a period from now.
    def wait(character)
      due = Combat.tick + POISON_TICKS
      State.set(character, State::POISON_TICK, due)
      (@due[due] ||= []) << character
    end

    # Takes a character's poison, or immunity, away.
    def clear(character)
      [State::POISON, State::POISON_TICK, State::POISONER].each { |key| character.remove_attribute(key) }
    end

    # The number of characters waiting to be seen to.
    def waiting
      @due.each_value.sum(&:size)
    end

    # Forgets everyone (for tests).
    def forget_all
      @due.clear
    end
  end
end

on :login do |player|
  Combat::Poison.resume(player)
end

schedule Combat::Poison::Ticker.new
