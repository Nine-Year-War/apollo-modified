# Teleother: teleports another player, if they accept.
#
# The spell opens a window asking them; it is cast, and its runes used,
# whatever they answer. The offer lasts as long as the window does: walking,
# another window or leaving closes it. Everything that stops a teleport is
# checked when the spell is cast and again when they accept.

require 'java'
java_import 'org.apollo.game.event.impl.SetInterfaceTextEvent'
java_import 'org.apollo.game.model.inter.InterfaceListener'

module Magic
  module Teleother
    # The "Teleport Option" window: who asks, where to, and its buttons.
    WINDOW = 12468
    CASTER_TEXT = 12558
    PLACE_TEXT = 12560
    ACCEPT_BUTTON = 12566
    DECLINE_BUTTON = 12568

    # The player attribute holding where the open window would take them.
    OFFER = 'magic.teleother_offer'

    BUSY = 'That player is busy at the moment.'
    THEY_CANT = "That player can't be teleported from there."

    # Forgets the offer when the window closes, however it does.
    class Closed
      include InterfaceListener

      def initialize(player)
        @player = player
      end

      def interfaceClosed
        @player.remove_attribute(OFFER)
      end
    end

    module_function

    def cast(player, spell, target)
      return unless target.active? and Utility.free?(player)

      refusal = Utility.refusal(player, spell) || target_refusal(target)
      return player.send_message(refusal) if refusal

      Utility.pay(player, spell)
      Utility.finish(player, spell)
      player.turn_to target.position
      offer(target, player.name, *spell.effect.drop(1))
    end

    # Why a player cannot be asked now, or nil.
    def target_refusal(target)
      if target.dead? or target.busy? or target.interface_set.open?
        BUSY
      elsif Teleports.refusal(target)
        THEY_CANT
      end
    end

    def offer(player, caster_name, destination, place)
      player.interface_set.open_window(Closed.new(player), WINDOW)
      player.set_attribute(OFFER, destination)
      player.send SetInterfaceTextEvent.new(CASTER_TEXT, caster_name)
      player.send SetInterfaceTextEvent.new(PLACE_TEXT, place)
    end

    # The player answered: a button from a window that has gone means nothing.
    def answered(player, accepted)
      destination = player.get_attribute(OFFER)
      return if destination.nil? or player.dead?

      player.interface_set.close # and with it the offer
      Teleports.teleport(player, destination, Teleports::TELEOTHER) if accepted
    end
  end

  Utility.effect(:teleother) do |player, spell, target|
    player.start_action(CastFromAfar.new(player, spell, target) { Teleother.cast(player, spell, target) })
  end
end

on(:button, Magic::Teleother::ACCEPT_BUTTON) { |player| Magic::Teleother.answered(player, true) }
on(:button, Magic::Teleother::DECLINE_BUTTON) { |player| Magic::Teleother.answered(player, false) }
