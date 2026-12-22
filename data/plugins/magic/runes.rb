# Runes: what spells are cast with, and what stands in for them.
#
# A spell needs so many runes of some kinds (Magic::Spell#runes). A player
# has as many of a kind as they carry, plus every combination rune that holds
# it (a mist rune is an air rune and a water rune at once), or an endless
# supply if they wield a staff of its element (a staff of fire, a fire
# battlestaff, a mystic lava staff...). That is how the client counts them on
# the spellbook to light a spell up, read from the scripts of the 377 cache's
# spell buttons (TestMagic checks every one against this file), so a spell the
# client shows as ready is one the server lets the player cast.
#
# Casting uses the runes up: none of an element a staff gives, then plain
# runes, then combination runes, those that count for two of the kinds still
# needed first.
#
# Runes are counted and taken by the inventory itself (Inventory#getAmount
# and #take), a call a kind, rather than by reading each of its 28 slots
# into Ruby.

require 'java'
java_import 'org.apollo.game.model.EquipmentConstants'

module Magic
  module Runes
    FIRE = 554
    WATER = 555
    AIR = 556
    EARTH = 557
    MIND = 558
    BODY = 559
    DEATH = 560
    NATURE = 561
    CHAOS = 562
    LAW = 563
    COSMIC = 564
    BLOOD = 565
    SOUL = 566

    # The names in messages ("You do not have enough Fire runes...").
    NAMES = {
      FIRE => 'Fire', WATER => 'Water', AIR => 'Air', EARTH => 'Earth', MIND => 'Mind', BODY => 'Body',
      DEATH => 'Death', NATURE => 'Nature', CHAOS => 'Chaos', LAW => 'Law', COSMIC => 'Cosmic', BLOOD => 'Blood',
      SOUL => 'Soul',
    }.freeze

    # Combination runes and the two elements each counts as.
    COMBINATIONS = {
      4694 => [WATER, FIRE], # steam
      4695 => [AIR, WATER],  # mist
      4696 => [AIR, EARTH],  # dust
      4697 => [AIR, FIRE],   # smoke
      4698 => [WATER, EARTH], # mud
      4699 => [EARTH, FIRE], # lava
    }.freeze

    # The staffs that give an endless supply of an element: the elemental
    # staffs, battlestaffs and mystic staffs, the lava staffs (earth and
    # fire) and the mud staffs (water and earth).
    STAFFS = {
      AIR => [1381, 1397, 1405],
      WATER => [1383, 1395, 1403, 6562, 6563],
      EARTH => [1385, 1399, 1407, 3053, 3054, 6562, 6563],
      FIRE => [1387, 1393, 1401, 3053, 3054],
    }.freeze

    NO_ELEMENTS = [].freeze

    # The elements each staff gives.
    STAFF_ELEMENTS = STAFFS.each_with_object({}) do |(element, staffs), elements|
      staffs.each { |staff| (elements[staff] ||= []) << element }
    end.transform_values(&:freeze).freeze

    # For each kind of rune, the combination runes that count as it.
    COMBINED_IN = COMBINATIONS.each_with_object(Hash.new(NO_ELEMENTS)) do |(combination, elements), kinds|
      elements.each { |element| kinds[element] = (kinds[element] + [combination]).freeze }
    end.freeze

    module_function

    # The elements the staff a player wields gives without runes.
    def staffed(player)
      weapon = player.equipment.get(EquipmentConstants::WEAPON)
      weapon ? STAFF_ELEMENTS.fetch(weapon.id, NO_ELEMENTS) : NO_ELEMENTS
    end

    # How many runes of a kind a player has, as the client counts them
    # (Float::INFINITY when a staff gives them).
    def count(player, rune, staffed = staffed(player))
      return Float::INFINITY if staffed.include?(rune)

      inventory = player.inventory
      COMBINED_IN[rune].sum(inventory.get_amount(rune)) { |combination| inventory.get_amount(combination) }
    end

    # The first kind of rune a player has too few of for a spell's runes
    # ([[id, amount], ...]), or nil if they have them all.
    def missing(player, runes)
      staffed = staffed(player)
      runes.find { |rune, amount| count(player, rune, staffed) < amount }&.first
    end

    # Uses up runes for a spell, which must not be missing any: plain runes
    # (usually all it takes), then combination runes for what is still
    # needed, those counting for two kinds still needed first.
    def use(player, runes)
      staffed = staffed(player)
      inventory = player.inventory
      needed = nil
      runes.each do |rune, amount|
        next if staffed.include?(rune)

        short = amount - inventory.take(rune, amount)
        (needed ||= {})[rune] = short if short.positive?
      end
      use_combinations(inventory, needed) if needed
    end

    # Takes combination runes for the runes still needed.
    def use_combinations(inventory, needed)
      2.downto(1) do |wanted|
        COMBINATIONS.each do |combination, elements|
          short = elements.map { |element| needed.fetch(element, 0) }.select(&:positive?)
          next unless short.size == wanted

          used = inventory.take(combination, wanted == 2 ? short.min : short.max)
          elements.each { |element| needed[element] -= used if needed.key?(element) }
        end
      end
    end

    def name(rune)
      NAMES.fetch(rune)
    end
  end
end
