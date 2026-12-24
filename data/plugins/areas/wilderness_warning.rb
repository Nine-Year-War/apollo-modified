# The warning on the way into the Wilderness: there is no ditch on this map, so
# a new player could walk out of Edgeville into it without noticing.
#
# A walk that leads into the Wilderness from outside is cut short at its edge.
# There the player is shown the game's own warning, and once they close it, is
# asked whether to go in. If they do, they walk on to where they had clicked.
# They may say not to be warned again, which is saved with them.
#
# Teleporting in is warned about the same way, where the player stands. What
# teleports players asks for it, and says what to do if they go:
#
#   Wilderness::Warning.before_teleport(player, destination) { ... }
#
# A player already inside is not warned, wherever they go: they know.

require 'java'
java_import 'org.apollo.game.event.impl.SetInterfaceHiddenEvent'
java_import 'org.apollo.game.event.impl.SetInterfaceTextEvent'
java_import 'org.apollo.game.model.SavedAttributes'
java_import 'org.apollo.game.scheduling.ScheduledTask'

module Wilderness
  module Warning
    # The window: "Proceed with caution. If you go much further north...".
    WINDOW = 1908

    # The chat box question after it, its title and its answers' buttons.
    QUESTION = 2469
    TITLE = 2470
    TITLE_TEXT = 'Go into the Wilderness?'
    Answer = Data.define(:text, :go_in, :off)
    ANSWERS = {
      2471 => Answer.new('Yes.', true, false),
      2472 => Answer.new("Yes, and don't warn me again.", true, true),
      2473 => Answer.new('No.', false, false),
    }.freeze

    # The two pairs of swords beside the title, of which one is to be hidden:
    # close together, for "Select an Option", or apart, for longer titles. The
    # client keeps whichever it was last told to.
    NARROW_SWORDS = 2476
    WIDE_SWORDS = 2479

    # The player attributes: true once they do not want the warning (saved),
    # and the Halt of a walk or teleport the warning is holding up.
    OFF = 'wilderness.warning_off'
    HALT = 'wilderness.halt'

    SavedAttributes.register(OFF)

    # A walk or teleport held up by the warning, and what becomes of it: once
    # the player stands still it shows them the window, and once they have
    # closed that, the question. It is over when they answer, or do anything
    # else instead.
    class Halt < ScheduledTask
      # The block takes the player in. If there is an edge, the first tile
      # inside, they must be standing next to it by then.
      def initialize(player, edge = nil, &go_in)
        super(1, true)
        @player = player
        @edge = edge
        @go_in = go_in
        @shown = nil
      end

      def execute
        return stop unless @player.active? and current?

        interfaces = @player.interface_set
        return if @player.walking_queue.size.positive? or (@shown and interfaces.contains(@shown))

        if interfaces.open? or not may_go_in?
          @player.remove_attribute(HALT)
        elsif @shown.nil?
          interfaces.open_window(@shown = WINDOW)
        else
          ask
        end
      end

      # Goes in, or not, if the question is open.
      def answer(go_in, off)
        return unless @shown == QUESTION

        @player.interface_set.close
        @player.set_attribute(OFF, true) if off
        @go_in.call if go_in and may_go_in?
      end

      private

      # Asks the question. It is over as soon as that is closed, by its answer,
      # by walking or by another interface: other questions look the same.
      # Hiding a part of it does not make the client draw it again, so that
      # comes before it is opened.
      def ask
        @player.send SetInterfaceHiddenEvent.new(NARROW_SWORDS, true)
        @player.send SetInterfaceHiddenEvent.new(WIDE_SWORDS, false)
        @player.send SetInterfaceTextEvent.new(TITLE, TITLE_TEXT)
        ANSWERS.each { |button, answer| @player.send SetInterfaceTextEvent.new(button, answer.text) }
        over = -> { @player.remove_attribute(HALT) if current? }
        @player.interface_set.open_dialogue(over, @shown = QUESTION)
      end

      # Whether this is still the last way in the player tried.
      def current?
        @player.get_attribute(HALT).equal?(self)
      end

      # Whether nothing keeps the player from going in, and they still stand
      # at the edge if that is the way.
      def may_go_in?
        return false if @player.dead? or @player.busy?
        return true if @edge.nil?

        here = @player.position
        here.height == @edge.height and [(here.x - @edge.x).abs, (here.y - @edge.y).abs].max == 1
      end
    end

    module_function

    # The player has clicked to walk, and their path is in the walking queue.
    # (If it leads nowhere, what they have open stays open, and so does this.)
    def walked(player)
      player.remove_attribute(HALT) unless player.interface_set.open?

      queue = player.walking_queue
      return unless near?(player.position, queue.size) and warned?(player)

      way_in = queue.cut_before { |tile| Wilderness.level(tile).positive? }
      return if way_in.empty?

      hold_up Halt.new(player, way_in.first) { way_in.each { |tile| queue.add_step(tile) } }, player
    end

    # A player is about to be teleported by the block: at once, unless it is
    # into the Wilderness and they are to be warned. Then it is called if they
    # agree to go, which may be a while: it must check again whatever may have
    # changed. They stop what they were doing, as for the teleport itself.
    def before_teleport(player, destination, &teleport)
      return teleport.call unless Wilderness.level(destination).positive? and warned?(player)

      player.stop_action
      player.walking_queue.clear
      player.interface_set.close
      hold_up Halt.new(player, &teleport), player
    end

    def hold_up(halt, player)
      player.set_attribute(HALT, halt)
      World.world.schedule(halt)
    end

    # Whether a player is to be warned if they go in from where they are.
    def warned?(player)
      Wilderness.level(player.position).zero? and not player.get_attribute(OFF)
    end

    # Whether a path of so many steps could reach the Wilderness: most clicks
    # are nowhere near it, and their paths need not be looked at.
    def near?(position, steps)
      [SURFACE, DUNGEONS].any? do |min_x, min_y, max_x, max_y|
        position.x.between?(min_x - steps, max_x + steps) and position.y.between?(min_y - steps, max_y + steps)
      end
    end

    # The player has clicked an answer.
    def answered(player, go_in, off = false)
      player.get_attribute(HALT)&.answer(go_in, off)
    end
  end
end

on(:event, :walk) { |_ctx, player, _event| Wilderness::Warning.walked(player) }
Wilderness::Warning::ANSWERS.each do |button, answer|
  on(:button, button) { |player| Wilderness::Warning.answered(player, answer.go_in, answer.off) }
end
