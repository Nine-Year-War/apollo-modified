# Equipment bonuses: what the items a character wears add to its attacks and
# defence.
#
# Bonuses come from Equipment.source, an object answering
#
#   bonuses(item_id) -> Bonuses for the item (Bonuses::NONE if it has none)
#
# The default source, BonusTable, reads data/item-bonuses.txt. Another source
# (a database, say) only needs that one method.
#
# A character's total is worked out when its equipment changes, not on every
# attack: it is cached against the equipment's modification count (and the
# source, so changing the source starts afresh). A change that leaves the
# same items in every slot (an arrow fired, a dart thrown) keeps the total.

require 'java'
java_import 'org.apollo.game.model.EquipmentConstants'

module Combat
  # An item's bonuses, as listed on the equipment tab. Attack types are
  # :stab, :slash, :crush, :magic and :ranged. The 2006 data has no ranged
  # strength or magic damage, so they stay 0: ranged strength comes from the
  # ammo (ammo.rb), and magic damage waits for magic.
  Bonuses = Data.define(:stab, :slash, :crush, :magic, :ranged,
                        :defence_stab, :defence_slash, :defence_crush, :defence_magic, :defence_ranged,
                        :strength, :ranged_strength, :magic_damage, :prayer) do
    def self.of(**bonuses)
      new(**members.to_h { |member| [member, bonuses.fetch(member, 0)] })
    end

    def attack(type)
      public_send(type)
    end

    def defence(type)
      public_send(Bonuses::DEFENCE_BY_TYPE.fetch(type))
    end

    def +(other)
      Bonuses.new(**to_h.merge(other.to_h) { |_, mine, theirs| mine + theirs })
    end
  end

  Bonuses::DEFENCE_BY_TYPE = {
    stab: :defence_stab, slash: :defence_slash, crush: :defence_crush,
    magic: :defence_magic, ranged: :defence_ranged,
  }.freeze

  Bonuses::NONE = Bonuses.of

  module Equipment
    # Every slot whose item counts towards a character's bonuses.
    SLOTS = [
      EquipmentConstants::HAT, EquipmentConstants::CAPE, EquipmentConstants::AMULET,
      EquipmentConstants::WEAPON, EquipmentConstants::CHEST, EquipmentConstants::SHIELD,
      EquipmentConstants::LEGS, EquipmentConstants::HANDS, EquipmentConstants::FEET,
      EquipmentConstants::RING, EquipmentConstants::ARROWS,
    ].freeze

    # Item bonuses from a text file: one item per line, its id then twelve
    # numbers (see the file's header). Anything after them is ignored.
    class BonusTable
      COLUMNS = %i[stab slash crush magic ranged
                   defence_stab defence_slash defence_crush defence_magic defence_ranged
                   strength prayer].freeze

      def self.load(path)
        table = {}
        File.foreach(path).with_index(1) do |line, number|
          next if line.strip.empty? or line.start_with?('#')

          numbers = line.split.first(COLUMNS.size + 1)
          unless numbers.size == COLUMNS.size + 1 and numbers.all? { |field| field.match?(/\A-?\d+\z/) }
            raise "#{path}:#{number}: expected an item id and #{COLUMNS.size} bonuses"
          end
          id, *values = numbers.map(&:to_i)
          table[id] = Bonuses.of(**COLUMNS.zip(values).to_h)
        end
        new(table)
      end

      def initialize(table)
        @table = table.freeze
      end

      def bonuses(item_id)
        @table.fetch(item_id, Bonuses::NONE)
      end

      def size
        @table.size
      end
    end

    BONUS_FILE = 'data/item-bonuses.txt'

    # The character attribute caching its total: [modification count, source
    # generation, bonuses, item ids by slot].
    CACHE = 'combat.bonuses'

    @source = BonusTable.load(BONUS_FILE)
    @generation = 0

    class << self
      # Where bonuses come from (see the top of this file).
      attr_reader :source, :generation

      def source=(source)
        @source = source
        @generation += 1
      end
    end

    module_function

    # The total bonuses of everything a character wears and wields.
    def bonuses_for(character)
      equipment = character.equipment
      count = equipment.modification_count
      generation = Equipment.generation
      cached = character.get_attribute(CACHE)
      return cached[2] if cached and cached[0] == count and cached[1] == generation

      ids = SLOTS.map { |slot| equipment.get(slot)&.id }
      same_items = cached && cached[1] == generation && cached[3] == ids
      bonuses = same_items ? cached[2] : total(equipment)
      character.set_attribute(CACHE, [count, generation, bonuses, ids.freeze].freeze)
      bonuses
    end

    # Adds up the bonuses of the items in an equipment inventory.
    def total(equipment)
      SLOTS.reduce(Bonuses::NONE) do |total, slot|
        item = equipment.get(slot)
        item.nil? ? total : total + Equipment.source.bonuses(item.id)
      end
    end
  end
end
