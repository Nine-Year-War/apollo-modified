# Equipment: the bonuses items give, and how wielded weapons behave.
#
# Both come from Equipment.source, an object answering
#
#   bonuses(item_id, name, slot) -> Bonuses for the item, worn in that slot
#   weapon(item_id, name)        -> WeaponProfile for the item, or nil if it is not a weapon
#
# (A real data source can ignore the slot; the estimates use it to tell
# weapons from armour.)
#
# Apollo has no item bonus data yet, so the default source, NameEstimates,
# derives both from item names: the metal ("Rune scimitar") sets the tier and
# the item type scales it. Real data (1.0.4) only needs a new source.

require 'java'
java_import 'org.apollo.game.model.EquipmentConstants'
java_import 'org.apollo.game.model.def.ItemDefinition'

module Combat
  # An item's bonuses, as listed on the equipment stats screen. Attack types
  # are :stab, :slash, :crush, :magic and :ranged.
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

  # How a weapon fights. Its bonuses are in its Bonuses, like any other item.
  WeaponProfile = Data.define(:name, :speed, :attack_type, :attack_animation, :block_animation)

  module Equipment
    UNARMED = WeaponProfile.new(name: 'Unarmed', speed: 4, attack_type: :crush,
                                attack_animation: 422, block_animation: 424)

    # Every slot whose item counts towards a character's bonuses.
    SLOTS = [
      EquipmentConstants::HAT, EquipmentConstants::CAPE, EquipmentConstants::AMULET,
      EquipmentConstants::WEAPON, EquipmentConstants::CHEST, EquipmentConstants::SHIELD,
      EquipmentConstants::LEGS, EquipmentConstants::HANDS, EquipmentConstants::FEET,
      EquipmentConstants::RING, EquipmentConstants::ARROWS,
    ].freeze

    # Estimates bonuses and weapon profiles from item names.
    module NameEstimates
      # Metal tiers, by an item name's first word, with the bonuses of a
      # scimitar of that metal: [attack, strength].
      METALS = {
        'bronze'  => [7, 6],   'iron'    => [10, 9],  'steel' => [15, 14], 'black'  => [19, 14],
        'mithril' => [21, 20], 'adamant' => [29, 28], 'rune'  => [45, 44], 'dragon' => [67, 66],
      }.freeze

      SLASH_ANIMATION = 451
      BLOCK_ANIMATION = 424

      # Weapon types: a name pattern, attack speed, attack type, attack
      # animation, and accuracy and power relative to a scimitar of the same
      # metal. Checked in order; the first match wins.
      WeaponType = Data.define(:pattern, :speed, :attack_type, :attack_animation, :accuracy, :power)

      WEAPON_TYPES = [
        WeaponType.new(pattern: /2h sword/,  speed: 7, attack_type: :slash, attack_animation: 407, accuracy: 1.0, power: 1.6),
        WeaponType.new(pattern: /battleaxe/, speed: 6, attack_type: :slash, attack_animation: SLASH_ANIMATION, accuracy: 0.85, power: 1.3),
        WeaponType.new(pattern: /warhammer/, speed: 6, attack_type: :crush, attack_animation: SLASH_ANIMATION, accuracy: 0.8, power: 1.25),
        WeaponType.new(pattern: /longsword/, speed: 5, attack_type: :slash, attack_animation: SLASH_ANIMATION, accuracy: 1.0, power: 1.1),
        WeaponType.new(pattern: /scimitar/,  speed: 4, attack_type: :slash, attack_animation: SLASH_ANIMATION, accuracy: 1.0, power: 1.0),
        WeaponType.new(pattern: /mace/,      speed: 5, attack_type: :crush, attack_animation: SLASH_ANIMATION, accuracy: 0.9, power: 0.9),
        WeaponType.new(pattern: /sword/,     speed: 4, attack_type: :stab,  attack_animation: SLASH_ANIMATION, accuracy: 0.9, power: 0.8),
        WeaponType.new(pattern: /spear/,     speed: 5, attack_type: :stab,  attack_animation: SLASH_ANIMATION, accuracy: 0.9, power: 0.9),
        WeaponType.new(pattern: /dagger/,    speed: 4, attack_type: :stab,  attack_animation: SLASH_ANIMATION, accuracy: 0.7, power: 0.5),
        WeaponType.new(pattern: /pickaxe/,   speed: 5, attack_type: :stab,  attack_animation: SLASH_ANIMATION, accuracy: 0.6, power: 0.6),
      ].freeze

      # Weapons which don't follow the metal tiers, by lower case name.
      SPECIAL_WEAPONS = {
        'abyssal whip' => [
          WeaponProfile.new(name: 'Abyssal whip', speed: 4, attack_type: :slash, attack_animation: 1658, block_animation: 1659),
          Bonuses.of(slash: 82, strength: 82),
        ],
      }.freeze

      # Defence bonus of a platebody of each metal; other armour is a fraction
      # of it, by type. It applies against stab, slash and crush alike.
      ARMOUR_DEFENCE = {
        'bronze' => 15, 'iron' => 21, 'steel' => 32, 'black' => 41,
        'mithril' => 46, 'adamant' => 65, 'rune' => 82, 'dragon' => 109,
      }.freeze

      ARMOUR_TYPES = [
        [/platebody/, 1.0], [/chainbody/, 0.6], [/platelegs/, 0.5], [/plateskirt/, 0.5],
        [/full helm/, 0.33], [/med helm/, 0.2], [/kiteshield/, 0.5], [/sq shield/, 0.35],
        [/boots/, 0.1], [/gloves|gauntlets/, 0.1],
      ].freeze

      module_function

      def weapon(_item_id, name)
        lower = name.downcase
        special = SPECIAL_WEAPONS[lower]
        return special[0] if special

        type = weapon_type(lower)
        WeaponProfile.new(name: name, speed: type ? type.speed : 5, attack_type: type ? type.attack_type : :slash,
                          attack_animation: type ? type.attack_animation : SLASH_ANIMATION,
                          block_animation: BLOCK_ANIMATION)
      end

      def bonuses(item_id, name, slot)
        lower = name.downcase
        special = SPECIAL_WEAPONS[lower]
        return special[1] if special

        slot == EquipmentConstants::WEAPON ? weapon_bonuses(item_id, name, lower) : armour_bonuses(lower)
      end

      def weapon_type(lower)
        WEAPON_TYPES.find { |type| type.pattern.match?(lower) }
      end

      def weapon_bonuses(item_id, name, lower)
        attack, strength = METALS[lower.split.first]
        return Bonuses::NONE if attack.nil?

        type = weapon_type(lower)
        accuracy, power = type ? [type.accuracy, type.power] : [0.8, 0.8]
        Bonuses.of(weapon(item_id, name).attack_type => (attack * accuracy).round, strength: (strength * power).round)
      end

      def armour_bonuses(lower)
        _, weight = ARMOUR_TYPES.find { |pattern, _| pattern.match?(lower) }
        return Bonuses::NONE if weight.nil?

        defence = (ARMOUR_DEFENCE.fetch(lower.split.first, 0) * weight).round
        Bonuses.of(defence_stab: defence, defence_slash: defence, defence_crush: defence)
      end
    end

    @source = NameEstimates

    class << self
      # Where bonuses and weapon profiles come from (see the top of this file).
      attr_accessor :source
    end

    module_function

    # The profile of the weapon a character wields.
    def weapon_for(character)
      item = character.equipment.get(EquipmentConstants::WEAPON)
      return UNARMED if item.nil?

      Equipment.source.weapon(item.id, ItemDefinition.for_id(item.id).name) || UNARMED
    end

    # The total bonuses of everything a character wears and wields.
    def bonuses_for(character)
      SLOTS.reduce(Bonuses::NONE) do |total, slot|
        item = character.equipment.get(slot)
        item.nil? ? total : total + Equipment.source.bonuses(item.id, ItemDefinition.for_id(item.id).name, slot)
      end
    end
  end
end
