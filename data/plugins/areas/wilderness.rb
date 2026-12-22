# The Wilderness: where it is, its levels, and its multi-way combat zones.
#
# It covers the north of the map, and the dungeons beneath: the game puts what
# is underground 6400 tiles north of what is above it. Its level starts at 1
# and goes up one every 8 tiles north, the same above and below; the client
# works it out itself for its overlay, so the server only opens that.
#
# Most of the Wilderness is single-way combat. The multi-way zones are where
# the game had them, by 2006Scape's list (GPL-3.0), squared off to the 8 by 8
# tile zones the game marks them by. The rest, dungeons included, is
# single-way.

module Wilderness
  # The Wilderness and its dungeons: [min_x, min_y, max_x, max_y].
  SURFACE = [2944, 3520, 3391, 3967].freeze
  DUNGEONS = [2944, 9920, 3391, 10367].freeze

  # The overlays with the skull and "Level: n", one for each.
  SURFACE_OVERLAY = 193
  DUNGEONS_OVERLAY = 197

  TILES_PER_LEVEL = 8

  MULTI_COMBAT = [
    [3008, 3600, 3071, 3711], # the Dark Warriors' Fortress and west of it
    [3136, 3520, 3327, 3607], # from the ditch north of Varrock
    [3072, 3608, 3327, 3647], # and across to the west
    [3192, 3648, 3327, 3839], # the east, up past the Bone Yard
    [3200, 3840, 3391, 3967], # the north-east: the Demonic Ruins, the Rogues' Castle
    [3008, 3856, 3199, 3903], # between it and the Lava Maze's north
    [2944, 3816, 2959, 3831], # the Chaos Temple in the west
    [2992, 3912, 3007, 3967], # by the Agility course
  ].freeze

  Areas.define(:wilderness, [SURFACE], overlay: SURFACE_OVERLAY)
  Areas.define(:wilderness_dungeons, [DUNGEONS], overlay: DUNGEONS_OVERLAY)
  Areas.define(:wilderness_multi_combat, MULTI_COMBAT, multi: true)

  module_function

  # The Wilderness level of a tile, or 0 outside the Wilderness.
  def level(position)
    x, y = position.x, position.y
    return 0 unless x.between?(SURFACE[0], SURFACE[2])

    south = [SURFACE[1], DUNGEONS[1]].find { |edge| y.between?(edge, edge + SURFACE[3] - SURFACE[1]) }
    south ? (y - south) / TILES_PER_LEVEL + 1 : 0
  end
end
