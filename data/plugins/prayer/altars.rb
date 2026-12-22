# Praying at an altar: any object whose first option is "Pray-at" refills
# Prayer points, unless another plugin says what praying at it does instead
# (Prayer::Altars.use: the magic plugin's Ancient altar switches spellbooks).
#
# The client walks the player to the altar itself and sends the option at
# once, so the player's AltarAction waits until they stand where the altar
# can be used from (the client's own test, CollisionMap#reached_object),
# then prays. If they stop short (the way was blocked), nothing happens.

require 'java'
java_import 'org.apollo.game.action.Action'
java_import 'org.apollo.game.model.Animation'
java_import 'org.apollo.game.model.Skill'
java_import 'org.apollo.game.model.def.StaticObjectDefinition'

module Prayer
  module Altars
    OPTION = 'Pray-at'
    PRAY_ANIMATION = 645

    # What praying at particular altars does instead, by object id.
    @uses = {}

    module_function

    # Makes praying at an altar call a block with the player and the altar,
    # instead of refilling their Prayer points.
    def use(id, &block)
      @uses[id] = block
    end

    # Whether an object is an altar to pray at.
    def altar?(id)
      StaticObjectDefinition.for_id(id).get_option(0)&.casecmp?(OPTION) || false
    end

    # The object with an id on a tile, or nil.
    def find(id, position)
      region = World.world.region_repository.get(position)
      region&.get_objects(position)&.find { |object| object.id == id }
    end

    # Whether a player stands where they can use an object: next to one of
    # its sides that is not barred, with no wall between.
    def reached?(player, object)
      definition = object.definition
      width, length = definition.width, definition.length
      width, length = length, width if object.rotation.odd?
      sides = definition.interaction_sides
      sides = ((sides << object.rotation) & 0xf) | (sides >> (4 - object.rotation)) unless object.rotation.zero?
      here = player.position
      at = object.position
      here.height == at.height and
        World.world.collision_map.reached_object(here.x, here.y, here.height, at.x, at.y, width, length, sides)
    end

    # Prays at an altar: refills a player's Prayer points, or does what
    # another plugin made praying at it do.
    def pray(player, object)
      player.turn_to object.position
      use = @uses[object.id]
      return use.call(player, object) if use

      skill = player.skill_set.get_skill(Skill::PRAYER)
      if skill.current_level < skill.maximum_level
        Prayer.set_points(player, skill.maximum_level)
        player.play_animation Animation.new(PRAY_ANIMATION)
        player.send_message 'You recharge your Prayer points.'
      else
        player.send_message 'You already have full Prayer points.'
      end
    end
  end

  # Waits for a player to reach an altar, then prays at it.
  class AltarAction < Action
    def initialize(player, object)
      super(1, true, player)
      @object = object
    end

    def execute
      player = character
      if Altars.reached?(player, @object)
        Altars.pray(player, @object)
        stop
      elsif player.walking_queue.size.zero?
        stop
      end
    end

    def equals(other)
      other.is_a?(AltarAction) and other.object == @object
    end

    attr_reader :object
  end
end

# Registered on ObjectActionEvent, not FirstObjectActionEvent, so as not to
# hide the ObjectActionEvent chain other plugins use (bank booths, rocks):
# events go to the chain of their most specific class that has one.
on :event, :object_action do |ctx, player, event|
  next unless event.option == 1 and Prayer::Altars.altar?(event.id)

  object = Prayer::Altars.find(event.id, event.position)
  player.start_action Prayer::AltarAction.new(player, object) if object
end
