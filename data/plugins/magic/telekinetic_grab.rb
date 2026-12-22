# Telekinetic Grab: takes an item off the ground from afar.
#
# The caster needs to see the item, not reach it: a fence, a counter or a
# river between makes no difference. The spell flies to it for a few ticks and
# only then is it taken, by the same rules as picking it up by hand
# (GroundItems#take), so whoever gets to it first has it. The spell is spent
# either way.

require 'java'
java_import 'org.apollo.game.model.Graphic'
java_import 'org.apollo.game.model.Projectile'
java_import 'org.apollo.game.model.def.ItemDefinition'
java_import 'org.apollo.game.scheduling.ScheduledTask'

module Magic
  module TelekineticGrab
    # The missile, and what plays on the item's tile as it arrives, in client
    # cycles from the cast: the same however far away the item is.
    MISSILE = 143
    IMPACT = 144
    LEAVES = 50
    ARRIVES = 70
    START_HEIGHT = 50
    END_HEIGHT = 10
    PITCH = 16
    OFFSET = 64

    # The ticks until the item is taken: the first after the missile arrives.
    TICKS = 3

    NO_ROOM = "You don't have enough space in your inventory."
    TOO_LATE = "Too late, it's gone!"

    module_function

    # Casts the spell at an item, from the tile this tick's step leaves the
    # caster on.
    def cast(player, spell, item, from)
      return unless Utility.free?(player)
      return player.send_message(TOO_LATE) unless item.on_ground?
      return player.send_message(NO_ROOM) unless room_for?(player.inventory, item)

      refusal = Utility.refusal(player, spell)
      return player.send_message(refusal) if refusal

      Utility.pay(player, spell)
      Utility.finish(player, spell)
      player.turn_to item.position
      world = World.world
      world.send_projectile(player, Projectile.new(from, item.position, nil, MISSILE, START_HEIGHT, END_HEIGHT, LEAVES,
                                                   ARRIVES, PITCH, OFFSET))
      world.send_graphic(player, item.position, Graphic.new(IMPACT, ARRIVES, 0))
      world.schedule(Grab.new(player, item))
    end

    # Whether an item would fit, at least some of it.
    def room_for?(inventory, item)
      inventory.free_slots.positive? or (ItemDefinition.stackable?(item.id) and inventory.contains(item.id))
    end

    # Takes the item when the missile gets there, unless someone has it.
    class Grab < ScheduledTask
      def initialize(player, item)
        super(TICKS, false)
        @player = player
        @item = item
      end

      def execute
        stop
        return if not @player.active? or @player.dead?

        @item.on_ground? ? World.world.ground_items.take(@player, @item) : @player.send_message(TOO_LATE)
      end
    end
  end

  Utility.effect(:grab) do |player, spell, id, position|
    item = World.world.ground_items.find(player, id, position)
    next if item.nil?

    player.start_action(CastFromAfar.new(player, spell, item) { |from| TelekineticGrab.cast(player, spell, item, from) })
  end
end
