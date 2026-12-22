# Areas plugin

The parts of the map with rules of their own: where any number may fight one
(multi-way combat), arenas, safe spots, places nobody can teleport out of.
The Wilderness and its multi-way zones are here; a minigame adds its own.
Current as of apollo-mod 1.0.6S.

## Files

| File | Contents |
|---|---|
| `areas.rb` | Defining areas, asking about a tile, and what the client shows (the crossed swords, overlays) |
| `wilderness.rb` | The Wilderness and its dungeons, their levels, and the multi-way zones |
| `commands.rb` | Admin `::area`: the areas where you stand, and the Wilderness level |

## Adding an area

An area is a name, rectangles (`[min_x, min_y, max_x, max_y]`, corners
included, and a plane or a range of them if not all four) and properties:

```ruby
Areas.define(:fight_pit, [[2374, 5128, 2424, 5168]],
             multi: true, pvp: true, no_teleport: 'You cannot leave the pit like that.')

on(:enter_area, :fight_pit) { |player, area| ... }
on(:leave_area, :fight_pit) { |player, area| ... }
```

| Property | Meaning | Who asks |
|---|---|---|
| `multi` | `true`: any number may fight one, and bursts, barrages and Retribution hit a crowd. `false`: single-way, even inside a multi-way area | combat |
| `pvp` | `true`: an arena. Anyone inside may fight anyone inside, whatever their levels, and nobody is skulled for it. `false`: nobody may fight | combat |
| `no_teleport` | The message for players who try to teleport out | magic |
| `overlay` | The interface laid over the game screen | this plugin |

Any other property is yours: `Areas.get(position, :my_property)`.

Where areas overlap, the one defined last decides, property by property: an
arena can stand in the Wilderness, or a single-way ring in a multi-way
arena. `Areas.remove(area)` takes one away; players in it are told they have
left at the end of the tick.

A plugin that uses this one names it as a dependency in its `plugin.xml`.

## Entering and leaving

`on :enter_area` and `on :leave_area` run once each, at the end of the tick
in which a player walks, teleports or logs in or out across an area's edge.
Leaving the world leaves every area, before the player is saved, so a
minigame can put its players back outside.

`player.areas` is where they were at the end of the last tick. For where
they are at this moment, ask about the tile: `Areas.multi?(player.position)`.

## The Wilderness

- `Wilderness.level(position)`: 1 at the ditch and one more every 8 tiles
  north, above ground and in the dungeons below; 0 outside.
- The client draws the level itself, on an overlay: 193 above ground, 197
  below.
- The multi-way zones are in `Wilderness::MULTI_COMBAT`, on the 8 by 8 tile
  blocks the game marks them by. Everywhere else, the dungeons included, is
  single-way.

## Speed

The engine's `AreaMap` does the work: it lists the rectangles touching each
64 by 64 map square, so a question about a tile looks at a handful of them
however many areas there are. A player costs a lookup only on a tick they
have moved. With 2000 players all moving, that is about 2 ms a tick; all
standing still, less than 0.1 ms.

## Testing

`TestAreaMap` tests the engine side; `TestMultiCombat` the levels and zones,
arenas, safe spots, and what the client is sent; `TestPluginEvents` the two
`on` events.

## Limits

- The only multi-way zones are the Wilderness's. Those elsewhere are mostly
  round monsters, and will come with them.
- The zones follow 2006Scape's list (GPL-3.0), squared off to the game's 8
  tile blocks: the 377 cache does not hold them.
