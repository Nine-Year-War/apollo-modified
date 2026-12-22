# Areas: the parts of the map with rules of their own.
#
# An area is a name, the rectangles it is made of and its properties:
#
#   Areas.define(:fight_pit, [[2374, 5128, 2424, 5168]],
#                multi: true, pvp: true, no_teleport: 'You cannot leave the pit like that.')
#
# Those that mean something so far:
#
#   multi       - true: multi-way combat. Any number may fight one, and
#                 bursts and barrages catch those round their target (combat)
#   pvp         - true: players may fight each other here whatever their
#                 levels, and are not skulled for it (an arena); false:
#                 nobody may (a lobby)
#   no_teleport - why players cannot teleport out (magic)
#   overlay     - the interface the client lays over the game screen
#
# Areas may overlap: where two say different things, the one defined last
# decides, so an arena goes over whatever part of the world it stands in.
# Anything may ask for any property (Areas.get), so content can add its own.
#
# To act on a player going in or out (on foot, teleporting, logging in or
# out), a plugin says so by the area's name:
#
#   on(:enter_area, :fight_pit) { |player, area| ... }
#   on(:leave_area, :fight_pit) { |player, area| ... }
#
# Finding a tile's areas and following players is the engine's (AreaMap): a
# lookup only touches the rectangles near the tile, and a player costs one
# only on a tick they have moved.

require 'java'
java_import 'org.apollo.game.event.impl.MultiCombatEvent'
java_import 'org.apollo.game.event.impl.OpenOverlayEvent'
java_import 'org.apollo.game.model.area.Area'

module Areas
  MULTI = 'multi'
  PVP = 'pvp'
  NO_TELEPORT = 'no_teleport'
  OVERLAY = 'overlay'

  ALL_PLANES = (0..3)

  module_function

  # Defines an area. Each rectangle is [min_x, min_y, max_x, max_y], both
  # corners included, on every plane unless it ends with one or a range.
  def define(name, rectangles, **properties)
    bounds = rectangles.map do |min_x, min_y, max_x, max_y, planes|
      planes = planes.nil? ? ALL_PLANES : Range.new(*Array(planes).minmax)
      Area::Bounds.new(min_x, min_y, max_x, max_y, planes.min, planes.max)
    end
    area = Area.new(name.to_s, bounds, properties.transform_keys(&:to_s))
    World.world.area_map.add(area)
    area
  end

  # Takes an area away again (a minigame's, when it is over).
  def remove(area)
    World.world.area_map.remove(area)
  end

  # What a tile's areas say about a property, or nil.
  def get(position, property)
    World.world.area_map.get(position, property.to_s)
  end

  # Whether a tile is in a multi-way combat area.
  def multi?(position)
    World.world.area_map.is(position, MULTI)
  end

  # Whether players may fight on a tile: true or false where an area says,
  # nil where the usual rules hold.
  def pvp(position)
    World.world.area_map.get(position, PVP)
  end

  # Why players cannot teleport from a tile, or nil if they can.
  def teleport_refusal(position)
    World.world.area_map.get(position, NO_TELEPORT)
  end

  # What the client shows of where its player is: the crossed swords of
  # multi-way combat, and an overlay. Each is sent only when it changes.
  module Display
    # The player attributes holding what the client was last sent.
    MULTI_SHOWN = 'areas.multi_shown'
    OVERLAY_SHOWN = 'areas.overlay_shown'

    module_function

    def update(player)
      position = player.position
      multi = Areas.multi?(position)
      if multi != player.get_attribute(MULTI_SHOWN)
        player.set_attribute(MULTI_SHOWN, multi)
        player.send MultiCombatEvent.new(multi)
      end
      overlay = Areas.get(position, OVERLAY) || OpenOverlayEvent::NONE
      if overlay != player.get_attribute(OVERLAY_SHOWN)
        player.set_attribute(OVERLAY_SHOWN, overlay)
        player.send OpenOverlayEvent.new(overlay)
      end
    end
  end

  World.world.area_map.add_listener { |player, _left, _entered| Display.update(player) }
end

# A client logging in may still show what it did when it lost its connection,
# so it is always told.
on :login do |player|
  Areas::Display.update(player)
end
