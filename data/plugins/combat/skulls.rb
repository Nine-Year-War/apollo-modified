# Skulls: the mark of a player who attacked someone who had not attacked them.
# A skulled player keeps none of their items when they die (see drops.rb).
#
# Whoever attacks first is the aggressor, and is skulled for SKULL_TICKS.
# Fighting back never skulls: the player attacked may hit the aggressor freely
# for as long after the aggressor's last attack on them. Attacking someone new
# starts the time again; going on with the same fight does not, but an
# aggressor whose skull runs out in the middle of one gets another with the
# next blow. Dying takes the skull away. Nobody is skulled for fighting in an
# arena (an area with pvp: true: see the areas plugin).
#
# The time left is what is saved, in ticks, not when it ends: the tick count
# starts again with the server, and a skull does not run down whilst its
# player is away. One task counts every skull down, a few ticks at a time.
#
# Who attacked whom is remembered by name, so logging out and in again does
# not turn the player attacked into the aggressor. It is not saved: only a
# server restart forgets it early.

require 'java'
java_import 'org.apollo.game.model.Player'

module Combat
  module Skulls
    # The players online with a skull, as keys.
    @skulled = {}

    # The tick of each aggressor's last attack on each player they attacked
    # first, by the encoded names of the two.
    @attacks = {}

    module_function

    # A character is attacking another: skulls it, if both are players and it
    # is the aggressor.
    def attacked(attacker, victim)
      return unless attacker.is_a?(Player) and victim.is_a?(Player)

      name, victim_name = attacker.encoded_name, victim.encoded_name
      return if remembered?(@attacks.dig(victim_name, name)) # fighting back
      return if Areas.pvp(victim.position)

      victims = (@attacks[name] ||= {})
      same_fight = remembered?(victims[victim_name])
      victims[victim_name] = Combat.tick
      skull(attacker) unless same_fight and skulled?(attacker)
    end

    def skulled?(player)
      @skulled.key?(player)
    end

    # Skulls a player for some ticks from now.
    def skull(player, ticks = SKULL_TICKS)
      State.set(player, State::SKULL_TICKS_LEFT, ticks)
      @skulled[player] = true
      player.skulled = true
    end

    # Takes a player's skull away.
    def unskull(player)
      player.remove_attribute(State::SKULL_TICKS_LEFT)
      @skulled.delete(player)
      player.skulled = false
    end

    # A player has died: their skull has done its work, and those they
    # attacked have had their revenge.
    def died(player)
      unskull(player)
      @attacks.delete(player.encoded_name)
    end

    # Gives a player who has logged in the skull they left with.
    def resume(player)
      left = State.get(player, State::SKULL_TICKS_LEFT, 0)
      skull(player, [left, SKULL_TICKS].min) if left.positive?
    end

    # Takes some ticks off every skull, and takes away those that have run
    # out. Players who have logged out are forgotten: theirs is saved.
    def count_down(ticks)
      @skulled.keys.each do |player|
        safely('counting down a skull', player) do
          left = State.get(player, State::SKULL_TICKS_LEFT, 0) - ticks
          if not player.active?
            @skulled.delete(player)
          elsif left.positive?
            State.set(player, State::SKULL_TICKS_LEFT, left)
          else
            unskull(player)
          end
        end
      end
    end

    # Forgets the attacks that no longer count.
    def forget_old_attacks
      @attacks.each_value { |victims| victims.select! { |_, tick| remembered?(tick) } }
      @attacks.reject! { |_, victims| victims.empty? }
    end

    # Whether an attack on a tick (or nil) still counts.
    def remembered?(tick)
      not tick.nil? and Combat.tick - tick < SKULL_TICKS
    end

    # The number of skulled players, and of aggressors remembered.
    def counts
      [@skulled.size, @attacks.size]
    end

    # Forgets every skull and attack (for tests).
    def clear
      @skulled.clear
      @attacks.clear
    end
  end
end

on :login do |player|
  Combat::Skulls.resume(player)
end

schedule(Combat::SKULL_COUNT_TICKS) do |task|
  safely('counting down skulls') { Combat::Skulls.count_down(Combat::SKULL_COUNT_TICKS) }
end
schedule(Combat::SKULL_TICKS / 4) { |task| safely('forgetting old attacks') { Combat::Skulls.forget_old_attacks } }
