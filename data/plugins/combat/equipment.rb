# Equipment bonuses: what the items a character wears add to its attacks and
# defence.
#
# Bonuses come from Equipment.source, an object answering
#
#   bonuses(item_id) -> Bonuses for the item (Bonuses::NONE if it has none)
#
# The default source, BonusTable, reads data/item-bonuses.txt. Another source
# (a database, say) only needs that one method.

require 'java'
java_import 'org.apollo.game.model.EquipmentConstants'

module Combat
  # An item's bonuses, as listed on the equipment tab. Attack types are
  # :stab, :slash, :crush, :magic and :ranged. The 2006 data has no ranged
  # strength or magic damage; they stay 0 until ranged and magic need them.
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

    @source = BonusTable.load(BONUS_FILE)

    class << self
      # Where bonuses come from (see the top of this file).
      attr_accessor :source
    end

    module_function

    # The total bonuses of everything a character wears and wields.
    def bonuses_for(character)
      SLOTS.reduce(Bonuses::NONE) do |total, slot|
        item = character.equipment.get(slot)
        item.nil? ? total : total + Equipment.source.bonuses(item.id)
      end
    end
  end
end
