# What a player loses by dying, and who gets it.
#
# A player keeps their KEPT_ITEMS most valuable items, or none if skulled, and
# one more with Protect Item. An item is one of a stack: a player with a
# thousand rune arrows keeps one of them. Everything else they carry and wear
# lands where they died, with their bones, and belongs to whoever dealt them
# the most damage: that player's alone for a minute, then everyone's (see
# org.apollo.game.model.region.GroundItems). Items that cannot be traded are
# never anyone else's: they stay the dead player's, to come back for.
#
# How many are kept is settled by the killing blow, before the prayers go
# out. Which ones is settled at the respawn, when the items land, in one step
# on the game thread: until then the engine lets a dying player do nothing
# with their items. The kept items and the lost ones are worked out first,
# from the same copy; then both inventories are emptied; and only then does
# anything land. So if something fails, items can be lost, but never doubled.

require 'java'
java_import 'org.apollo.game.model.Direction'
java_import 'org.apollo.game.model.Item'
java_import 'org.apollo.game.model.Position'
java_import 'org.apollo.game.model.def.ItemDefinition'
java_import 'org.apollo.game.model.def.UntradeableItems'

module Combat
  module Drops
    # How far from where a player died their items may land, when there is no
    # room left there.
    SPILL_DISTANCE = 3

    # The steps from a tile to its neighbours.
    STEPS = [[Direction::WEST, -1, 0], [Direction::EAST, 1, 0], [Direction::SOUTH, 0, -1], [Direction::NORTH, 0, 1]].freeze

    module_function

    # How many items a player would keep if they died now.
    def kept_count(player)
      (Skulls.skulled?(player) ? 0 : KEPT_ITEMS) + (Prayer.active?(player, :protect_item) ? 1 : 0)
    end

    # Takes what a player loses off them and puts it on the ground, for the
    # player with an encoded name. What they keep ends up in their inventory.
    def lose_items(player, loot_owner, count)
      kept, lost = split([*player.inventory.items, *player.equipment.items].compact, count)
      place = player.position
      replace(player.equipment, [])
      replace(player.inventory, kept)
      player.request_save # before anyone can take them (see Player#requestSave)

      own = player.encoded_name
      land(place, [[loot_owner, BONES, 1]] + lost.map { |id, amount| [UntradeableItems.contains(id) ? own : loot_owner, id, amount] })
    end

    # Splits items into those kept, the most valuable, and those lost, each
    # as pairs of an id and an amount. Of items worth the same, the first are
    # kept.
    def split(items, count)
      kept, lost = [], []
      items.sort_by.with_index { |item, index| [-item.definition.value, index] }.each do |item|
        keep = [count, item.amount].min
        count -= keep
        kept << [item.id, keep] if keep.positive?
        lost << [item.id, item.amount - keep] if item.amount > keep
      end
      [kept, lost]
    end

    # Empties an inventory and fills it with other items, telling the client
    # once. It is told even if nothing changed: whilst its player was dying it
    # may have moved items about that the server left where they were.
    def replace(inventory, items)
      inventory.stop_firing_events
      begin
        inventory.clear
        items.each { |id, amount| inventory.add(id, amount) }
      ensure
        inventory.start_firing_events
      end
      inventory.force_refresh
    end

    # Puts items on the ground, each an owner's encoded name, an id and an
    # amount: on a tile, or the nearest with room that can be walked to from
    # it. With no room on any (a thousand items lie round them), they are
    # lost, and not kept, or filling the ground would be a way not to lose
    # anything.
    def land(place, items)
      tiles = [place]
      spilled = false
      items.each do |owner, id, amount|
        # items that do not stack lie on the ground one by one
        parts = ItemDefinition.stackable?(id) ? [amount] : Array.new(amount, 1)
        parts.each do |part|
          until tiles.empty? or World.world.ground_items.drop(owner, id, part, tiles.first)
            tiles.shift
            tiles.concat(tiles_around(place)) unless spilled
            spilled = true
          end
          LOGGER.warning("no room round #{place} for item #{id} x #{part}: lost") if tiles.empty?
        end
      end
    end

    # The tiles within SPILL_DISTANCE steps of a tile, nearest first, without
    # it.
    def tiles_around(place)
      found = [place]
      edge = [place]
      SPILL_DISTANCE.times do
        edge = edge.flat_map do |tile|
          STEPS.filter_map do |direction, x, y|
            Position.new(tile.x + x, tile.y + y, tile.height) if World.world.collision_map.traversable(tile, direction)
          end
        end.uniq - found
        found.concat(edge)
      end
      found.drop(1)
    end
  end
end
