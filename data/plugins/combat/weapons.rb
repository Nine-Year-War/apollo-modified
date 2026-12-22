# Weapons: how each kind of weapon fights, and the combat tab it shows.
#
# A weapon class (dagger, scimitar, whip...) owns a combat tab interface. The
# tab's buttons are its stances: each has an attack type (what the hit is
# checked against), an attack style (accurate, aggressive...) and an
# animation. Clicking the n-th button sets client config 43 to n; the server
# keeps n as the player's stance and carries it to the next weapon, clamped to
# the buttons that weapon has.
#
# Every item wielded gets a WeaponProfile: its class, plus anything the item
# does differently (speed, animations, a special attack). Profiles come from
# RULES, matched against the item's name in order; the first match wins.
#
# A weapon also sets how its wielder stands, walks and runs: a whip or a 2h
# sword is held differently. Those animations, like the attack and block
# ones, follow 2006Scape's MeleeData (GPL-3.0), checked against the cache:
#
# - Attack animations are the cache's "masked" ones (priority 6), which play
#   on the upper body while the legs keep walking, so an attack on the tick a
#   player steps into reach looks right. The client holds a player still
#   while a full-body animation plays, so those are avoided: 390 is the
#   masked twin of the full-body slash 451 (the same frames).
# - Spears use the spear set made for Guthan's warspear: 2080 lunge, 2081
#   swipe, 2082 pound (one run of frames in the cache).
# - Every animation must be one the client's cache (the 377 cache) has: the
#   client looks animations up by id and fails on one past the end.
# - Bows (426), crossbows (427) and Karil's crossbow (2075) are masked too.
#   Thrown weapons use 806 (929 for knives), which are full-body: as in the
#   game, a thrower stands still to throw.
#
# A ranged weapon also has a range in tiles and says what it fires: a set
# of ammo item ids (the ammo slot must hold one), :thrown (it is its own
# ammo) or :crystal (it makes its own arrows). A bow fires arrows up to its
# wood's tier: bronze and iron from a plain bow, steel from oak, mithril from
# willow, adamant from maple, rune from yew and magic. Ranges and speeds are
# the commonly documented ones; see ammo.rb for the ammo itself.
#
# Interface, button and layer ids are from the 377 cache: see
# org.apollo.tools.InterfaceDumper.

require 'java'
java_import 'org.apollo.game.model.EquipmentConstants'
java_import 'org.apollo.game.model.MovementAnimations'
java_import 'org.apollo.game.model.def.ItemDefinition'

module Combat
  # One button on a combat tab.
  Stance = Data.define(:name, :button, :attack_type, :style_name, :animation) do
    def style
      Styles.find(style_name)
    end
  end

  # A kind of weapon. combat_style is :melee or :ranged; special_bar and
  # special_button are nil for tabs without a special attack bar. range and
  # ammo are a ranged weapon's (see the top of this file), nil for melee.
  WeaponClass = Data.define(:name, :interface, :name_text, :model, :special_bar, :special_button,
                            :speed, :block_animation, :movement, :combat_style, :stances, :range, :ammo)

  # How a particular item fights: its class, and its own speed and
  # animations. attack_animations has one animation per stance, in the order
  # of the tab's buttons. poison is the mark after a poisoned weapon's name
  # ('p', '+'...), or nil. Its special attack, if any, is in specials.rb.
  WeaponProfile = Data.define(:item_id, :name, :weapon_class, :speed, :attack_animations, :block_animation,
                              :movement, :range, :ammo, :poison) do
    # The animation of an attack with the stance at an index on the tab.
    def attack_animation(index)
      attack_animations[index]
    end
  end

  module Weapons
    def self.stance(name, button, attack_type, style_name, animation)
      Stance.new(name:, button:, attack_type:, style_name:, animation:)
    end

    # Stand, walk and run animations (the turning ones stay the default).
    def self.movement(stand, walk, run)
      MovementAnimations.of(stand, walk, run)
    end

    DEFAULT_MOVEMENT = MovementAnimations::DEFAULT
    POLEARM_MOVEMENT = movement(809, 1146, 1210) # staves, halberds, Guthan's warspear

    def self.melee(name, interface:, name_text:, model:, special_bar:, special_button:, speed:, stances:,
                   block_animation: 404, movement: DEFAULT_MOVEMENT)
      WeaponClass.new(name:, interface:, name_text:, model:, special_bar:, special_button:, speed:,
                      block_animation:, movement:, combat_style: :melee, stances: stances.freeze, range: nil,
                      ammo: nil)
    end

    def self.ranged(name, interface:, name_text:, model:, special_bar:, special_button:, speed:, animation:, buttons:,
                    range:, ammo:)
      accurate, rapid, longrange = buttons
      stances = [stance('Accurate', accurate, :ranged, 'ranged accurate', animation),
                 stance('Rapid', rapid, :ranged, 'rapid', animation),
                 stance('Longrange', longrange, :ranged, 'longrange', animation)]
      WeaponClass.new(name:, interface:, name_text:, model:, special_bar:, special_button:, speed:,
                      block_animation: 404, movement: DEFAULT_MOVEMENT, combat_style: :ranged,
                      stances: stances.freeze, range:, ammo:)
    end

    # Tabs shared by several classes are listed once and reused.
    dagger_tab = { interface: 2276, name_text: 2279, model: 2277, special_bar: 7574, special_button: 7562 }
    dagger_stances = [
      stance('Stab', 2282, :stab, 'accurate', 412), stance('Lunge', 2285, :stab, 'aggressive', 412),
      stance('Slash', 2284, :slash, 'aggressive', 390), stance('Block', 2283, :stab, 'defensive', 412),
    ]
    scimitar_tab = { interface: 2423, name_text: 2426, model: 2424, special_bar: 7599, special_button: 7587 }
    scimitar_stances = [
      stance('Chop', 2429, :slash, 'accurate', 390), stance('Slash', 2432, :slash, 'aggressive', 390),
      stance('Lunge', 2431, :stab, 'controlled', 412), stance('Block', 2430, :slash, 'defensive', 390),
    ]
    axe_tab = { interface: 1698, name_text: 1701, model: 1699, special_bar: 7499, special_button: 7487 }
    axe_stances = [
      stance('Chop', 1704, :slash, 'accurate', 395), stance('Hack', 1707, :slash, 'aggressive', 395),
      stance('Smash', 1706, :crush, 'aggressive', 401), stance('Block', 1705, :slash, 'defensive', 395),
    ]

    CLASSES = {
      unarmed: melee('Unarmed', interface: 5855, name_text: 5857, model: nil, special_bar: 7749,
                     special_button: 7737, speed: 4, block_animation: 424, stances: [
                       stance('Punch', 5860, :crush, 'accurate', 422), stance('Kick', 5862, :crush, 'aggressive', 423),
                       stance('Block', 5861, :crush, 'defensive', 422),
                     ]),
      dagger: melee('Dagger', **dagger_tab, speed: 4, stances: dagger_stances),
      sword: melee('Sword', **dagger_tab, speed: 4, stances: dagger_stances),
      scimitar: melee('Scimitar', **scimitar_tab, speed: 4, stances: scimitar_stances),
      longsword: melee('Longsword', **scimitar_tab, speed: 5, stances: scimitar_stances),
      claws: melee('Claws', interface: 7762, name_text: 7765, model: 7763, special_bar: 7800, special_button: 7788,
                   speed: 4, stances: [
                     stance('Chop', 7768, :slash, 'accurate', 390), stance('Slash', 7771, :slash, 'aggressive', 390),
                     stance('Lunge', 7770, :stab, 'controlled', 412), stance('Block', 7769, :slash, 'defensive', 390),
                   ]),
      mace: melee('Mace', interface: 3796, name_text: 3799, model: 3797, special_bar: 7624, special_button: 7612,
                  speed: 5, stances: [
                    stance('Pound', 3802, :crush, 'accurate', 401), stance('Pummel', 3805, :crush, 'aggressive', 401),
                    stance('Spike', 3804, :stab, 'controlled', 401), stance('Block', 3803, :crush, 'defensive', 401),
                  ]),
      warhammer: melee('Warhammer', interface: 425, name_text: 428, model: 426, special_bar: 7474, special_button: 7462,
                       speed: 6, stances: [
                         stance('Pound', 433, :crush, 'accurate', 401), stance('Pummel', 432, :crush, 'aggressive', 401),
                         stance('Block', 431, :crush, 'defensive', 401),
                       ]),
      axe: melee('Axe', **axe_tab, speed: 5, stances: axe_stances),
      battleaxe: melee('Battleaxe', **axe_tab, speed: 6, stances: axe_stances),
      two_handed: melee('2h sword', interface: 4705, name_text: 4708, model: 4706, special_bar: 7699,
                        special_button: 7687, speed: 7, movement: movement(2561, 2562, 2563), stances: [
                          stance('Chop', 4711, :slash, 'accurate', 407), stance('Slash', 4714, :slash, 'aggressive', 407),
                          stance('Smash', 4713, :crush, 'aggressive', 406), stance('Block', 4712, :slash, 'defensive', 407),
                        ]),
      spear: melee('Spear', interface: 4679, name_text: 4682, model: 4680, special_bar: 7674, special_button: 7662,
                   speed: 5, stances: [
                     stance('Lunge', 4685, :stab, 'controlled', 2080), stance('Swipe', 4688, :slash, 'controlled', 2081),
                     stance('Pound', 4687, :crush, 'controlled', 2082), stance('Block', 4686, :stab, 'defensive', 2080),
                   ]),
      halberd: melee('Halberd', interface: 8460, name_text: 8463, model: 8461, special_bar: 8493, special_button: 8481,
                     speed: 7, movement: POLEARM_MOVEMENT, stances: [
                       stance('Jab', 8466, :stab, 'controlled', 412), stance('Swipe', 8468, :slash, 'aggressive', 440),
                       stance('Fend', 8467, :stab, 'defensive', 412),
                     ]),
      pickaxe: melee('Pickaxe', interface: 5570, name_text: 5573, model: 5571, special_bar: 7724, special_button: 7712,
                     speed: 5, stances: [
                       stance('Spike', 5576, :stab, 'accurate', 401), stance('Impale', 5579, :stab, 'aggressive', 401),
                       stance('Smash', 5578, :crush, 'aggressive', 400), stance('Block', 5577, :stab, 'defensive', 401),
                     ]),
      whip: melee('Whip', interface: 12290, name_text: 12293, model: 12291, special_bar: 12323, special_button: 12311,
                  speed: 4, block_animation: 1659, movement: movement(1832, 1660, 1661), stances: [
                    stance('Flick', 12298, :slash, 'accurate', 1658), stance('Lash', 12297, :slash, 'controlled', 1658),
                    stance('Deflect', 12296, :slash, 'defensive', 1658),
                  ]),
      # melee with a staff; autocasting (the tab's spell slot) comes with magic in 1.0.5
      staff: melee('Staff', interface: 328, name_text: 331, model: 329, special_bar: 18566, special_button: 18560,
                   speed: 5, block_animation: 420, movement: POLEARM_MOVEMENT, stances: [
                     stance('Bash', 336, :crush, 'accurate', 406), stance('Pound', 335, :crush, 'aggressive', 406),
                     stance('Focus', 334, :crush, 'defensive', 406),
                   ]),
      scythe: melee('Scythe', interface: 776, name_text: 779, model: 777, special_bar: nil, special_button: nil,
                    speed: 7, stances: [
                      stance('Reap', 782, :slash, 'accurate', 440), stance('Chop', 785, :stab, 'aggressive', 440),
                      stance('Jab', 784, :crush, 'aggressive', 440), stance('Block', 783, :slash, 'defensive', 440),
                    ]),
      bow: ranged('Bow', interface: 1764, name_text: 1767, model: 1765, special_bar: 7549, special_button: 7537,
                  speed: 4, animation: 426, buttons: [1772, 1771, 1770], range: 7, ammo: Ammo.ids(:arrow, 2)),
      crossbow: ranged('Crossbow', interface: 1749, name_text: 1752, model: 1750, special_bar: 7524,
                       special_button: 7512, speed: 6, animation: 427, buttons: [1757, 1756, 1755], range: 7,
                       ammo: Ammo.ids(:bolt)),
      thrown: ranged('Thrown', interface: 4446, name_text: 4449, model: 4447, special_bar: 7649, special_button: 7637,
                     speed: 3, animation: 806, buttons: [4454, 4453, 4452], range: 4, ammo: :thrown),
    }.freeze

    # Which class an item belongs to, by its lower case name, and anything it
    # does differently. Checked in order: put specific names first.
    #
    # Overrides: speed, block_animation, movement, range, ammo, and either
    # attack_animation (every stance) or attack_animations (one per stance,
    # in button order).
    Rule = Data.define(:pattern, :weapon_class, :overrides)

    def self.rule(pattern, weapon_class, **overrides)
      Rule.new(pattern:, weapon_class:, overrides:)
    end

    # Each bow wood and the arrow tier its bows fire up to (see ammo.rb).
    BOW_WOODS = { 'oak' => 3, 'willow' => 4, 'maple' => 5, 'yew' => 6, 'magic' => 6 }.freeze

    BOW_RULES = BOW_WOODS.flat_map do |wood, tier|
      [rule(/\A#{wood} longbow\z/, :bow, speed: 6, range: 9, ammo: Ammo.ids(:arrow, tier)),
       rule(/\A#{wood} shortbow\z/, :bow, ammo: Ammo.ids(:arrow, tier))]
    end

    RULES = [
      rule(/\Aabyssal whip\z/, :whip),
      rule(/\Agranite maul\z/, :warhammer, speed: 7, attack_animation: 1665, block_animation: 1666,
                                         movement: movement(1662, 1663, 1664)),
      rule(/\Atzhaar-ket-om\z/, :warhammer, speed: 7, attack_animation: 2661, movement: movement(2065, 2064, 1664)),
      # stab and lunge thrust, slash slashes
      rule(/\Adragon dagger/, :dagger, attack_animations: [402, 402, 390, 402]),
      rule(/\Atzhaar-ket-em\z/, :mace),
      rule(/\Atoktz-xil-ak\z/, :sword),
      rule(/\Atoktz-xil-ek\z/, :dagger),
      rule(/\Atoktz-mej-tal\z/, :staff, speed: 6),
      rule(/\Atoktz-xil-ul\z/, :thrown, speed: 4, range: 5, attack_animation: 2614),
      rule(/\Adharoks (greataxe|axe)/, :battleaxe, speed: 7, attack_animation: 2067,
                                                movement: movement(2065, 1663, 1664)),
      rule(/\Averacs flail/, :mace, attack_animation: 2062, block_animation: 2063, movement: movement(1832, 1830, 1831)),
      rule(/\Atorags hammer/, :warhammer, speed: 5, attack_animation: 2068),
      rule(/\Aguthans (warspear|spear)/, :spear, movement: POLEARM_MOVEMENT),
      rule(/\Aahrims staff/, :staff, speed: 6),
      rule(/\Akarils (crossbow|x-bow)/, :crossbow, speed: 4, range: 8, ammo: Ammo.ids(:bolt_rack),
                                         attack_animation: 2075, movement: movement(2074, 2076, 2077)),
      *BOW_RULES,
      rule(/\Alongbow\z/, :bow, speed: 6, range: 9),
      rule(/crystal bow/, :bow, speed: 5, range: 10, ammo: :crystal),
      rule(/\Aogre bow\z/, :bow, speed: 8, range: 10, ammo: Ammo.ids(:ogre_arrow)),
      rule(/\Acomp ogre bow\z/, :bow, speed: 5, range: 10, ammo: Ammo.ids(:ogre_arrow)),
      rule(/\Aseercull\z/, :bow, speed: 5, range: 8, ammo: Ammo.ids(:arrow, 6)),
      rule(/2h sword\z/, :two_handed),
      rule(/halberd\z/, :halberd),
      rule(/\Ascythe\z/, :scythe),
      rule(/claws\z/, :claws),
      rule(/longsword\z/, :longsword),
      rule(/scimitar\z/, :scimitar),
      rule(/battleaxe\z/, :battleaxe),
      rule(/pickaxe\z/, :pickaxe),
      rule(/thrownaxe\z/, :thrown, speed: 5),
      rule(/dart(\(.+\))?\z/, :thrown, range: 3),
      rule(/knife(\(.+\))?\z/, :thrown, attack_animation: 929),
      rule(/javelin(\(.+\))?\z/, :thrown, speed: 6, range: 5),
      rule(/(\A| )axe\z|hatchet\z/, :axe),
      rule(/warhammer\z|mjolnir\z|\Agadderhammer\z|maul\z/, :warhammer),
      rule(/mace\z|flail\z/, :mace),
      rule(/spear(\(.+\))?\z/, :spear),
      rule(/dagger(\(.+\))?\z/, :dagger),
      rule(/sword\z|\Aexcalibur\z|\Asilverlight\z|\Adarklight\z|blade\z|\Amachete\z/, :sword),
      rule(/staff|wand\z/, :staff),
      rule(/crossbow|c'bow|x-bow/, :crossbow),
      rule(/longbow|shortbow|\Aseercull\z|bow\z|bow full\z/, :bow),
    ].freeze

    # The mark after a poisoned weapon's name (see MELEE_POISON).
    POISON_MARK = /\((p|\+|s|kp)\)\z/

    # Items in the weapon slot that match no rule, such as a rubber chicken.
    DEFAULT_CLASS = :scimitar

    UNARMED = WeaponProfile.new(item_id: nil, name: 'Unarmed', weapon_class: CLASSES.fetch(:unarmed), speed: 4,
                                attack_animations: CLASSES.fetch(:unarmed).stances.map(&:animation).freeze,
                                block_animation: 424, movement: DEFAULT_MOVEMENT, range: nil, ammo: nil, poison: nil)

    @profiles = {}

    module_function

    # The profile of an item, by its id and name. Profiles are cached by id.
    def profile(item_id, name)
      @profiles[item_id] ||= begin
        lower = name.downcase
        rule = RULES.find { |candidate| candidate.pattern.match?(lower) }
        weapon_class = CLASSES.fetch(rule ? rule.weapon_class : DEFAULT_CLASS)
        overrides = rule ? rule.overrides : {}
        WeaponProfile.new(item_id: item_id, name: name, weapon_class: weapon_class,
                          speed: overrides.fetch(:speed, weapon_class.speed),
                          attack_animations: attack_animations(weapon_class, overrides),
                          block_animation: overrides.fetch(:block_animation, weapon_class.block_animation),
                          movement: overrides.fetch(:movement, weapon_class.movement),
                          range: overrides.fetch(:range, weapon_class.range),
                          ammo: overrides.fetch(:ammo, weapon_class.ammo),
                          poison: name[POISON_MARK, 1])
      end
    end

    # One attack animation per stance: the rule's, or the class's.
    def attack_animations(weapon_class, overrides)
      stances = weapon_class.stances
      animations = overrides[:attack_animations] || Array.new(stances.size) do |index|
        overrides.fetch(:attack_animation, stances[index].animation)
      end
      unless animations.size == stances.size
        raise ArgumentError, "#{weapon_class.name} has #{stances.size} stances, not #{animations.size} animations"
      end

      animations.freeze
    end

    # The profile of the weapon a character wields. Called many times a tick
    # in fights, so the item's name is only read the first time.
    def profile_for(character)
      item = character.equipment.get(EquipmentConstants::WEAPON)
      return UNARMED if item.nil?

      @profiles[item.id] || profile(item.id, ItemDefinition.for_id(item.id).name.to_s)
    end

    # The index of a character's stance on its weapon's tab: the one chosen,
    # or the last if the weapon has fewer buttons.
    def stance_index(character)
      stances = profile_for(character).weapon_class.stances
      [State.get(character, State::STANCE, 0), stances.size - 1].min
    end

    # The stance a character fights with.
    def stance_for(character)
      profile_for(character).weapon_class.stances[stance_index(character)]
    end

    # The animation a character attacks with: its weapon's, for its stance.
    def attack_animation_for(character)
      profile_for(character).attack_animation(stance_index(character))
    end

    # Makes a player stand, walk and run the way their weapon is held.
    def apply_movement(player)
      player.movement_animations = profile_for(player).movement
    end

    def choose_stance(character, index)
      State.set(character, State::STANCE, index)
    end

    # The class and stance index of a combat tab button, or nil.
    def button(id)
      BUTTONS[id]
    end

    BUTTONS = CLASSES.values.uniq(&:interface).each_with_object({}) do |weapon_class, buttons|
      weapon_class.stances.each_with_index { |stance, index| buttons[stance.button] = [weapon_class, index] }
    end.freeze
  end
end
