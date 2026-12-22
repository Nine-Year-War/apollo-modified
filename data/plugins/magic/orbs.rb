# Charging orbs: an unpowered orb and an elemental spell at the element's
# obelisk make its orb. The caster goes on until they run out of orbs or
# runes, or do something else.

require 'java'
java_import 'org.apollo.game.action.Action'
java_import 'org.apollo.game.model.def.ItemDefinition'

module Magic
  module Orbs
    WRONG_OBELISK = 'Nothing interesting happens.'

    # Charges a player's orbs, one after another, once they are at the
    # obelisk (the client walks them there).
    class ChargeAction < Action
      attr_reader :spell, :obelisk

      def initialize(player, spell, obelisk)
        super(1, true, player)
        @spell = spell
        @obelisk = obelisk
        @charging = false
      end

      def execute
        player = character
        if @charging or Prayer::Altars.reached?(player, @obelisk)
          start(player) unless @charging
          stop unless charge(player)
        elsif player.walking_queue.size.zero?
          stop # stopped short of it
        end
      end

      # Goes from checking every tick for having arrived to an orb at a time.
      def start(player)
        @charging = true
        set_delay @spell.ticks
        player.turn_to @obelisk.position
      end

      # Charges an orb. Returns whether to go on.
      def charge(player)
        refusal = Utility.refusal(player, @spell)
        if refusal
          player.send_message refusal
          return false
        end
        return false unless player.inventory.transact { fill(player) }

        Utility.finish(player, @spell)
        true
      end

      # Swaps the runes and an unpowered orb for the spell's.
      def fill(player)
        Utility.pay(player, @spell)
        player.inventory.add(@spell.effect[2], 1).zero?
      end

      def equals(other)
        other.is_a?(ChargeAction) and other.spell == @spell and other.obelisk == @obelisk
      end
    end
  end

  Utility.effect(:charge_orb) do |player, spell, id, position|
    obelisk = Prayer::Altars.find(id, position)
    next if obelisk.nil? # not where the client says

    if id == spell.effect[1]
      player.start_action Orbs::ChargeAction.new(player, spell, obelisk)
    else
      player.send_message Orbs::WRONG_OBELISK
    end
  end
end
