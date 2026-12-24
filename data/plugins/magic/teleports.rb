# Teleports: the spells of both books, and the teleport itself, for anything
# that sends a player somewhere the way the game does (tablets and jewellery,
# say, or a minigame):
#
#   Magic::Teleports.teleport(player, Position.new(3222, 3218))
#
# Into the Wilderness, they are warned first and may stay (see the areas
# plugin's wilderness_warning.rb).
#
# A player who teleports stops what they were doing and is held still and
# busy (Character#setBusyUntil) for a few ticks while it plays, then arrives.
# They can still be hit in that time, and dying ends it. They land on the
# spot or a tile or two from it, so a crowd does not land in a heap.
#
# What stops a teleport: being above level 20 in the Wilderness, an area that
# says so (see the areas plugin), and whatever else asks to. The combat plugin
# asks about Tele Block, and ends a freeze when its victim gets away:
#
#   Magic::Teleports.refuse { |player| why they cannot teleport, or nil }
#   Magic::Teleports.arrived { |player| ... }

require 'java'
java_import 'org.apollo.game.model.Animation'
java_import 'org.apollo.game.model.Direction'
java_import 'org.apollo.game.model.Graphic'
java_import 'org.apollo.game.model.Position'
java_import 'org.apollo.game.scheduling.ScheduledTask'

module Magic
  module Teleports
    # How a teleport looks: the animation, a Graphic, how many ticks later the
    # player arrives, and the animation they land with (nil for none).
    Style = Data.define(:animation, :graphic, :ticks, :landing)

    MODERN = Style.new(animation: 714, graphic: Graphic.new(308, 45, 100), ticks: 3, landing: 715)
    ANCIENT = Style.new(animation: 1979, graphic: Graphic.new(392, 0, 0), ticks: 3, landing: nil)
    TELEOTHER = Style.new(animation: 1816, graphic: Graphic.new(342, 0, 100), ticks: 3, landing: 715)

    BOOK_STYLES = { modern: MODERN, ancient: ANCIENT }.freeze

    DEEPEST_WILDERNESS_LEVEL = 20
    TOO_DEEP = "You can't teleport above level #{DEEPEST_WILDERNESS_LEVEL} in the Wilderness."

    # How many steps from its spot a teleport may land.
    SPREAD = 2
    STEPS = { Direction::WEST => [-1, 0], Direction::EAST => [1, 0], Direction::SOUTH => [0, -1],
              Direction::NORTH => [0, 1] }.freeze

    @refusals = []
    @arrivals = []

    # Where the rolls for the landing spot come from: Random, or a stand-in
    # that tests set.
    @random = Random

    class << self
      attr_accessor :random
    end

    module_function

    # Adds a check of whether a player may teleport: the block returns why
    # not, or nil.
    def refuse(&check)
      @refusals << check
    end

    # Adds something to do when a player has teleported.
    def arrived(&action)
      @arrivals << action
    end

    # Why a player cannot teleport from where they are, or nil if they can.
    def refusal(player)
      position = player.position
      return TOO_DEEP if Wilderness.level(position) > DEEPEST_WILDERNESS_LEVEL

      refusal = Areas.teleport_refusal(position)
      @refusals.each { |check| refusal ||= check.call(player) }
      refusal
    end

    # Teleports a player, if they may: they are told why not. One who has to
    # be warned of the Wilderness first goes once they agree, if they still
    # may. What it costs is for the block to take: it is called as the
    # teleport starts, which it stops by returning false.
    def teleport(player, destination, style = MODERN, &pay)
      return unless may_leave?(player)

      Wilderness::Warning.before_teleport(player, destination) do
        start(player, destination, style) if may_leave?(player) and (pay.nil? or pay.call)
      end
    end

    # Whether a player may teleport now. They are told why not.
    def may_leave?(player)
      return false if player.dead? or player.busy?

      refusal = refusal(player)
      player.send_message refusal if refusal
      refusal.nil?
    end

    # Starts a teleport that nothing stops.
    def start(player, destination, style)
      player.stop_action
      player.walking_queue.clear
      player.interface_set.close
      now = World.world.tick
      arrival = now + style.ticks + 1 # the first tick is the one that shows it start
      player.hold_movement(now, arrival)
      player.busy_until = arrival
      player.play_animation Animation.new(style.animation)
      player.play_graphic style.graphic
      World.world.schedule(Arrival.new(player, destination, style))
    end

    # Brings a teleporting player to where they are going, unless they have
    # died or left on the way.
    class Arrival < ScheduledTask
      def initialize(player, destination, style)
        super(style.ticks, false)
        @player = player
        @destination = destination
        @style = style
      end

      def execute
        stop
        Teleports.arrive(@player, @destination, @style) if @player.active? and not @player.dead?
      end
    end

    def arrive(player, destination, style)
      player.teleport landing_spot(destination)
      player.play_animation Animation.new(style.landing) if style.landing
      @arrivals.each { |action| action.call(player) }
    end

    # A tile up to SPREAD steps from a teleport's spot: each step is one that
    # could be walked, so nobody lands in a wall or on the wrong side of one.
    def landing_spot(spot)
      collision = World.world.collision_map
      SPREAD.times do
        direction, (dx, dy) = STEPS.to_a[@random.rand(0..STEPS.size)] # one more: stay put
        next if direction.nil? or not collision.traversable(spot, direction)

        spot = Position.new(spot.x + dx, spot.y + dy, spot.height)
      end
      spot
    end
  end

  Utility.effect(:teleport) do |player, spell|
    Teleports.teleport(player, spell.effect[1], Teleports::BOOK_STYLES.fetch(spell.book)) do
      next false unless Utility.free?(player)

      # asked again: if they were warned first, the runes may have gone since
      refusal = Utility.refusal(player, spell)
      if refusal
        player.send_message refusal
        next false
      end
      Utility.pay(player, spell)
      Utility.finish(player, spell)
      true
    end
  end
end
