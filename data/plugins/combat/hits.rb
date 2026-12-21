# Hits in flight: those that land on a later tick than the attack, such as
# arrows.
#
# Every pending hit waits in one queue, keyed by the tick it lands on, and a
# single task lands the tick's hits at the start of each tick's scheduled
# tasks, before any character acts (so a hit that kills stops the victim's
# turn). With 2000 players fighting at range that is one task and a lookup a
# tick, not a task per arrow.
#
# A hit's damage was rolled when it was fired. When it lands it does what a
# melee hit does (Combat.resolve_hit), unless the victim has logged out or
# died in the meantime. The attacker may have logged out, died or started
# another fight: the hit still lands, as a projectile in the air does.

require 'java'
java_import 'org.apollo.game.scheduling.ScheduledTask'

module Combat
  module Hits
    # The hits one attack sends: their damages, landing together, and the
    # special that sent them (or nil).
    Pending = Data.define(:attacker, :victim, :damages, :style, :special)

    # Lands the hits due each tick. It runs before every other task.
    class Lander < ScheduledTask
      def initialize
        super(1, true)
      end

      def execute
        Hits.land
      end

      def getOrder
        -1
      end
    end

    # The pending hits, by the tick they land on.
    @due = {}

    module_function

    # Queues the hits of an attack to land some ticks from now.
    def queue(ticks, attacker, victim, damages, style, special = nil)
      raise ArgumentError, "hits land at least a tick later, not #{ticks}" unless ticks.positive?

      (@due[Combat.tick + ticks] ||= []) << Pending.new(attacker:, victim:, damages:, style:, special:)
    end

    # Lands every hit due by a tick (by default this one). There are only
    # ever a few ticks queued, one per tick of the longest flight.
    def land(tick = Combat.tick)
      @due.keys.select { |due| due <= tick }.sort.each { |due| land_all(@due.delete(due)) }
    end

    # Lands hits, each on its own: one that fails is logged and the rest
    # still land (see Combat.safely).
    def land_all(hits)
      hits.each do |pending|
        victim = pending.victim
        Combat.safely('landing a hit', victim) do
          pending.damages.each do |damage|
            break unless victim.active? and not Combat.dying?(victim)

            Combat.resolve_hit(pending.attacker, victim, damage, pending.style, pending.special)
          end
        end
      end
    end

    # Forgets every hit in flight at a character (when it respawns: a hit
    # from before its death must not land on its new life).
    def forget(victim)
      @due.each_value { |hits| hits.reject! { |pending| pending.victim.equal?(victim) } }
    end

    # The number of attacks whose hits have not landed yet.
    def pending
      @due.each_value.sum(&:size)
    end

    # Forgets every pending hit (for tests).
    def clear
      @due.clear
    end
  end
end

schedule Combat::Hits::Lander.new
