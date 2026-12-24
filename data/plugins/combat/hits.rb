# Hits in flight: those that land on a later tick than the attack, such as
# arrows and spells.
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
#
# A poisoned arrow, bolt or thrown weapon that does damage may poison
# (poison.rb).
#
# An arrow, bolt or thrown weapon lands under the victim with its hit, where
# the shooter can pick it up, unless it breaks (AMMO_BREAK_CHANCE); it joins
# the shooter's pile there (see org.apollo.game.model.region.GroundItems).
#
# A spell's hit carries its Cast (magic.rb): it lands as Magic.land says,
# and its impact graphic (or the splash) is shown on the tick before, with
# the delay that makes the client play it on the very cycle the missile
# arrives. Shown any earlier, a graphic the target plays in the meantime
# (its own spell, an arrow's draw) would replace it: a character shows one
# at a time.

require 'java'
java_import 'org.apollo.game.scheduling.ScheduledTask'

module Combat
  module Hits
    # The hits one attack sends: their damages, landing together, the
    # special that sent them (or nil), the spell's Cast (or nil) and the
    # item each shot leaves on the ground (or nil).
    Pending = Data.define(:attacker, :victim, :damages, :style, :special, :cast, :ammo)

    # Lands the hits due each tick. It runs before every other task.
    class Lander < ScheduledTask
      def initialize
        super(1, true)
      end

      def execute
        safely('landing hits') { Hits.land } # a task that raises never runs again
      end

      def getOrder
        -1
      end
    end

    # The pending hits, by the tick they land on.
    @due = {}

    # Where the rolls for ammo breaking come from: Random, or a stand-in that
    # tests set.
    @random = Random

    class << self
      attr_accessor :random
    end

    module_function

    # Queues the hits of an attack to land some ticks from now.
    def queue(ticks, attacker, victim, damages, style, special = nil, cast = nil, ammo: nil)
      raise ArgumentError, "hits land at least a tick later, not #{ticks}" unless ticks.positive?

      pending = Pending.new(attacker:, victim:, damages:, style:, special:, cast:, ammo:)
      (@due[Combat.tick + ticks] ||= []) << pending
      Magic.show_impact(pending) if cast and ticks == 1 # this tick's look ahead has been
    end

    # Lands every hit due by a tick (by default this one), then shows the
    # impacts of the spells landing on the next. There are only ever a few
    # ticks queued, one per tick of the longest flight. (Hits due earlier are
    # those of a tick that went wrong before it got to them.)
    def land(tick = Combat.tick)
      @due.keys.select { |due| due <= tick }.sort.each { |due| land_all(@due.delete(due)) }
      show_impacts(@due[tick + 1])
    end

    # Lands hits, each on its own: one that fails is logged and the rest
    # still land (see safely).
    def land_all(hits)
      hits.each do |pending|
        victim = pending.victim
        safely('landing a hit', victim) do
          if pending.cast
            Magic.land(pending) if victim.active? and not Combat.dying?(victim)
          else
            pending.damages.each do |damage|
              break unless victim.active? and not Combat.dying?(victim)

              dealt = Combat.resolve_hit(pending.attacker, victim, damage, pending.style, pending.special)
              Poison.from_ammo(pending.attacker, victim, pending.ammo) if dealt.positive?
            end
          end
        end
        safely('dropping ammo', victim) { drop_ammo(pending) } if pending.ammo
      end
    end

    # Leaves each shot's ammo under the victim, unless it breaks: the
    # shooter's, to pick up, joining their pile there. Where there is no room
    # (a full tile) it is lost.
    def drop_ammo(pending, random = Hits.random)
      shots = pending.damages.size
      shots.times do
        next if random.rand < AMMO_BREAK_CHANCE

        World.world.ground_items.drop(pending.attacker.encoded_name, pending.ammo, 1, pending.victim.position)
      end
    end

    # Shows the impacts of spells landing on the next tick.
    def show_impacts(hits)
      hits&.each do |pending|
        next unless pending.cast

        safely('showing a spell landing', pending.victim) { Magic.show_impact(pending) }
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
