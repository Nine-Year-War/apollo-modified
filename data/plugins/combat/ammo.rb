# Ammunition: what ranged weapons fire, and how it flies.
#
# An AmmoType is a kind of arrow, bolt or thrown weapon: the item ids that
# are that kind (poisoned ones too), its ranged strength (which sets the max
# hit), and the graphics the client draws: the one on the attacker as the
# shot is drawn back or thrown (draw, nil for none) and the projectile. Bows
# and crossbows take theirs from the ammo slot; thrown weapons are their own
# ammo, used up as they are thrown; the crystal bow makes its own arrows.
#
# A Flight is how a projectile moves: its heights, the client cycle it
# appears on, how many cycles it takes per tile, its pitch and how far from
# the attacker it appears (see org.apollo.game.model.Projectile). A client
# cycle is 20 ms, so 30 make a tick. The hit lands on the first tick after
# the projectile does (see Ranged.launch), which keeps the hit splat in step
# with what players see.
#
# Graphic ids are matched to each metal by the colours the cache gives the
# item and the graphic. The client runs the 377 cache and looks graphics up
# by id, so every id must be one that cache has (TestClientIds checks).

require 'set'

module Combat
  Flight = Data.define(:start_height, :end_height, :delay, :per_tile, :pitch, :offset) do
    # The client cycle a projectile flying a distance lands on.
    def arrival(distance)
      delay + per_tile * distance
    end
  end

  AmmoType = Data.define(:name, :ids, :kind, :tier, :strength, :draw, :projectile, :flight)

  module Ammo
    # Arrows fly from chest to chest; bolts flatter; thrown weapons leave the
    # hand sooner; javelins are thrown long and low.
    ARROW_FLIGHT = Flight.new(start_height: 43, end_height: 31, delay: 41, per_tile: 5, pitch: 15, offset: 11)
    BOLT_FLIGHT = Flight.new(start_height: 38, end_height: 36, delay: 41, per_tile: 5, pitch: 5, offset: 11)
    THROWN_FLIGHT = Flight.new(start_height: 40, end_height: 36, delay: 32, per_tile: 5, pitch: 15, offset: 11)
    JAVELIN_FLIGHT = Flight.new(start_height: 38, end_height: 36, delay: 42, per_tile: 5, pitch: 1, offset: 120)

    def self.type(name, ids, kind, strength, draw, projectile, flight, tier: 0)
      AmmoType.new(name:, ids: ids.freeze, kind:, tier:, strength:, draw:, projectile:, flight:)
    end

    # Arrow tiers: a bow fires arrows up to its tier (see weapons.rb).
    TYPES = [
      type('Bronze arrow', [882, 883, 5616, 5622], :arrow, 7, 19, 10, ARROW_FLIGHT, tier: 1),
      type('Iron arrow', [884, 885, 5617, 5623], :arrow, 10, 18, 9, ARROW_FLIGHT, tier: 2),
      type('Steel arrow', [886, 887, 5618, 5624], :arrow, 16, 20, 11, ARROW_FLIGHT, tier: 3),
      type('Mithril arrow', [888, 889, 5619, 5625], :arrow, 22, 21, 12, ARROW_FLIGHT, tier: 4),
      type('Adamant arrow', [890, 891, 5620, 5626], :arrow, 31, 22, 13, ARROW_FLIGHT, tier: 5),
      type('Rune arrow', [892, 893, 5621, 5627], :arrow, 49, 24, 15, ARROW_FLIGHT, tier: 6),
      type('Ice arrows', [78], :arrow, 16, 25, 16, ARROW_FLIGHT, tier: 1),
      type('Ogre arrow', [2866], :ogre_arrow, 22, 243, 242, ARROW_FLIGHT),
      type('Bolts', [877, 878, 6061, 6062], :bolt, 10, nil, 27, BOLT_FLIGHT),
      type('Opal bolts', [879], :bolt, 14, nil, 27, BOLT_FLIGHT),
      type('Pearl bolts', [880], :bolt, 48, nil, 27, BOLT_FLIGHT),
      type('Barbed bolts', [881], :bolt, 12, nil, 27, BOLT_FLIGHT),
      type('Bolt rack', [4740], :bolt_rack, 55, nil, 27, BOLT_FLIGHT),
      type('Crystal bow', (4212..4223).to_a - [4213], :crystal, 70, 250, 249, ARROW_FLIGHT),

      type('Bronze dart', [806, 812, 5628, 5635], :thrown, 1, 232, 226, THROWN_FLIGHT),
      type('Iron dart', [807, 813, 5629, 5636], :thrown, 3, 233, 227, THROWN_FLIGHT),
      type('Steel dart', [808, 814, 5630, 5637], :thrown, 4, 234, 228, THROWN_FLIGHT),
      type('Black dart', [3093, 3094, 5631, 5638], :thrown, 6, 273, 34, THROWN_FLIGHT),
      type('Mithril dart', [809, 815, 5632, 5639], :thrown, 7, 235, 229, THROWN_FLIGHT),
      type('Adamant dart', [810, 816, 5633, 5640], :thrown, 10, 236, 230, THROWN_FLIGHT),
      type('Rune dart', [811, 817, 5634, 5641], :thrown, 14, 237, 231, THROWN_FLIGHT),
      type('Bronze knife', [864, 870, 5654, 5661], :thrown, 3, 219, 212, THROWN_FLIGHT),
      type('Iron knife', [863, 871, 5655, 5662], :thrown, 4, 220, 213, THROWN_FLIGHT),
      type('Steel knife', [865, 872, 5656, 5663], :thrown, 7, 221, 214, THROWN_FLIGHT),
      type('Black knife', [869, 874, 5658, 5665], :thrown, 8, 222, 215, THROWN_FLIGHT),
      type('Mithril knife', [866, 873, 5657, 5664], :thrown, 10, 223, 216, THROWN_FLIGHT),
      type('Adamant knife', [867, 875, 5659, 5666], :thrown, 14, 224, 217, THROWN_FLIGHT),
      type('Rune knife', [868, 876, 5660, 5667], :thrown, 24, 225, 218, THROWN_FLIGHT),
      type('Bronze thrownaxe', [800], :thrown, 5, 43, 36, THROWN_FLIGHT),
      type('Iron thrownaxe', [801], :thrown, 7, 42, 35, THROWN_FLIGHT),
      type('Steel thrownaxe', [802], :thrown, 11, 44, 37, THROWN_FLIGHT),
      type('Mithril thrownaxe', [803], :thrown, 16, 45, 38, THROWN_FLIGHT),
      type('Adamant thrownaxe', [804], :thrown, 23, 46, 39, THROWN_FLIGHT),
      type('Rune thrownaxe', [805], :thrown, 36, 48, 41, THROWN_FLIGHT),
      type('Bronze javelin', [825, 831, 5642, 5648], :thrown, 6, 206, 200, JAVELIN_FLIGHT),
      type('Iron javelin', [826, 832, 5643, 5649], :thrown, 10, 207, 201, JAVELIN_FLIGHT),
      type('Steel javelin', [827, 833, 5644, 5650], :thrown, 12, 208, 202, JAVELIN_FLIGHT),
      type('Mithril javelin', [828, 834, 5645, 5651], :thrown, 18, 209, 203, JAVELIN_FLIGHT),
      type('Adamant javelin', [829, 835, 5646, 5652], :thrown, 28, 210, 204, JAVELIN_FLIGHT),
      type('Rune javelin', [830, 836, 5647, 5653], :thrown, 42, 211, 205, JAVELIN_FLIGHT),
      type('Toktz-xil-ul', [6522], :thrown, 49, nil, 442, THROWN_FLIGHT),
    ].freeze

    BY_ID = TYPES.each_with_object({}) { |type, by_id| type.ids.each { |id| by_id[id] = type } }.freeze

    # The poison on each poisoned item (a mark in RANGED_POISON): ammo that
    # can be poisoned lists its ids clean, (p), (+) and (s).
    POISON = TYPES.select { |type| type.ids.size == 4 }.each_with_object({}) do |type, marks|
      type.ids.drop(1).zip(RANGED_POISON.keys) { |id, mark| marks[id] = mark }
    end.freeze

    module_function

    # The ammo type of an item, or nil.
    def for_id(id)
      BY_ID[id]
    end

    # The ids of every ammo type of a kind (up to a tier, for arrows), for a
    # weapon's list of what it fires.
    def ids(kind, max_tier = nil)
      TYPES.select { |type| type.kind == kind and (max_tier.nil? or type.tier <= max_tier) }
           .flat_map(&:ids).to_set.freeze
    end
  end
end
