# Weapon and armour profiles.
#
# Apollo has no item bonus data yet, so bonuses are derived from item names:
# the metal ("Rune scimitar") sets the tier and the item type scales it. This
# works with any cache and gives sensible relative strengths. It is a stand-in
# until real bonus tables are added, which only needs profile_for to change.

require 'java'
java_import 'org.apollo.game.model.EquipmentConstants'
java_import 'org.apollo.game.model.def.ItemDefinition'

module Combat
  module Equipment
    # How a weapon fights: its attack speed in ticks, the animations used, and
    # its bonuses.
    WeaponProfile = Data.define(:name, :speed, :attack_animation, :block_animation, :attack_bonus, :strength_bonus)

    UNARMED = WeaponProfile.new(name: 'Unarmed', speed: 4, attack_animation: 422, block_animation: 424,
                                attack_bonus: 0, strength_bonus: 0)

    # Metal tiers, by an item name's first word, with the bonuses of a
    # scimitar of that metal: [attack, strength].
    METALS = {
      'bronze'  => [7, 6],   'iron'    => [10, 9],  'steel' => [15, 14], 'black'  => [19, 14],
      'mithril' => [21, 20], 'adamant' => [29, 28], 'rune'  => [45, 44], 'dragon' => [67, 66],
    }.freeze

    # Weapon types: a name pattern, attack speed, attack animation, and
    # accuracy and power relative to a scimitar of the same metal. Checked in
    # order; the first match wins.
    WeaponType = Data.define(:pattern, :speed, :attack_animation, :accuracy, :power)

    SLASH_ANIMATION = 451
    BLOCK_ANIMATION = 424

    WEAPON_TYPES = [
      WeaponType.new(pattern: /2h sword/,  speed: 7, attack_animation: 407, accuracy: 1.0,  power: 1.6),
      WeaponType.new(pattern: /battleaxe/, speed: 6, attack_animation: SLASH_ANIMATION, accuracy: 0.85, power: 1.3),
      WeaponType.new(pattern: /warhammer/, speed: 6, attack_animation: SLASH_ANIMATION, accuracy: 0.8,  power: 1.25),
      WeaponType.new(pattern: /longsword/, speed: 5, attack_animation: SLASH_ANIMATION, accuracy: 1.0,  power: 1.1),
      WeaponType.new(pattern: /scimitar/,  speed: 4, attack_animation: SLASH_ANIMATION, accuracy: 1.0,  power: 1.0),
      WeaponType.new(pattern: /mace/,      speed: 5, attack_animation: SLASH_ANIMATION, accuracy: 0.9,  power: 0.9),
      WeaponType.new(pattern: /sword/,     speed: 4, attack_animation: SLASH_ANIMATION, accuracy: 0.9,  power: 0.8),
      WeaponType.new(pattern: /spear/,     speed: 5, attack_animation: SLASH_ANIMATION, accuracy: 0.9,  power: 0.9),
      WeaponType.new(pattern: /dagger/,    speed: 4, attack_animation: SLASH_ANIMATION, accuracy: 0.7,  power: 0.5),
      WeaponType.new(pattern: /pickaxe/,   speed: 5, attack_animation: SLASH_ANIMATION, accuracy: 0.6,  power: 0.6),
    ].freeze

    # Weapons which don't follow the metal tiers, by exact (lower case) name.
    SPECIAL_WEAPONS = {
      'abyssal whip' => WeaponProfile.new(name: 'Abyssal whip', speed: 4, attack_animation: 1658, block_animation: 1659,
                                          attack_bonus: 82, strength_bonus: 82),
    }.freeze

    # Defence bonus of a platebody of each metal; other armour is a fraction
    # of it, by type.
    ARMOUR_DEFENCE = {
      'bronze' => 15, 'iron' => 21, 'steel' => 32, 'black' => 41,
      'mithril' => 46, 'adamant' => 65, 'rune' => 82, 'dragon' => 109,
    }.freeze

    ARMOUR_TYPES = [
      [/platebody/, 1.0], [/chainbody/, 0.6], [/platelegs/, 0.5], [/plateskirt/, 0.5],
      [/full helm/, 0.33], [/med helm/, 0.2], [/kiteshield/, 0.5], [/sq shield/, 0.35],
      [/boots/, 0.1], [/gloves|gauntlets/, 0.1],
    ].freeze

    ARMOUR_SLOTS = [
      EquipmentConstants::HAT, EquipmentConstants::CHEST, EquipmentConstants::SHIELD,
      EquipmentConstants::LEGS, EquipmentConstants::HANDS, EquipmentConstants::FEET,
    ].freeze

    module_function

    # The weapon profile of a weapon, by its item name. Pure: no game state.
    def weapon_profile(name)
      return UNARMED if name.nil?

      lower = name.downcase
      special = SPECIAL_WEAPONS[lower]
      return special if special

      type = WEAPON_TYPES.find { |t| t.pattern.match?(lower) }
      attack, strength = METALS.fetch(lower.split.first, [0, 0])
      accuracy, power = type ? [type.accuracy, type.power] : [0.8, 0.8]

      WeaponProfile.new(name: name, speed: type ? type.speed : 5,
                        attack_animation: type ? type.attack_animation : SLASH_ANIMATION,
                        block_animation: BLOCK_ANIMATION,
                        attack_bonus: (attack * accuracy).round, strength_bonus: (strength * power).round)
    end

    # The defence bonus of a piece of armour, by its item name. Pure.
    def armour_defence(name)
      return 0 if name.nil?

      lower = name.downcase
      base = ARMOUR_DEFENCE.fetch(lower.split.first, 0)
      _, weight = ARMOUR_TYPES.find { |pattern, _| pattern.match?(lower) }
      weight ? (base * weight).round : 0
    end

    # The name of the item a character has equipped in a slot, or nil.
    def equipped_name(character, slot)
      item = character.equipment.get(slot)
      item.nil? ? nil : ItemDefinition.for_id(item.id).name
    end

    # The profile of the weapon a character is wielding.
    def weapon_for(character)
      weapon_profile(equipped_name(character, EquipmentConstants::WEAPON))
    end

    # The total defence bonus of a character's armour.
    def defence_bonus_for(character)
      ARMOUR_SLOTS.sum { |slot| armour_defence(equipped_name(character, slot)) }
    end
  end
end
