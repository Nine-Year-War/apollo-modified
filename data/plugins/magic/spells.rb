# The combat spells of both spellbooks: what each needs and what it does.
#
# A Spell has:
#
#   key, name     - :fire_wave, 'Fire Wave' (the name the staff tab shows)
#   book          - :modern or :ancient (spellbooks.rb)
#   family        - :strike, :bolt, :blast, :wave, :curse, :bind, :god,
#                   :rush, :burst, :blitz, :barrage... (chaos gauntlets raise
#                   bolts; Charge raises god spells)
#   button        - its button on the spellbook, which the client sends when
#                   it is cast on a player
#   level, skills - the Magic level it needs, and any other ({ SLAYER => 55 }
#                   for Magic Dart); current levels, as the client checks
#   runes         - [[rune, amount], ...] (runes.rb)
#   staff         - a Staff that must be wielded to cast it, or nil
#   animation     - the caster's
#   cast_graphic  - [graphic, height] on the caster, or nil
#   missile       - a Missile flying from caster to target, or nil (bursts,
#                   barrages and god spells strike where the target stands)
#   release       - the client cycle the missile leaves the caster on; the
#                   hit lands as if a missile flew, even without one
#   impact        - [graphic, height] on the target when it lands (a
#                   splash instead if it misses)
#   max_hit       - the most damage it deals, a Proc of the caster's current
#                   Magic level (Magic Dart), or nil if it deals none
#   experience    - Magic experience for casting it, hit or miss (damage
#                   adds more)
#   effect        - what a hit does besides damage, or nil:
#                     [:freeze, ticks]          held still (binds, ice)
#                     [:lower, skill, fraction] a stat not already lowered
#                                               drops by a share of its level
#                     [:drain_prayer, points]   (Saradomin Strike)
#                     [:heal, fraction]         the caster heals a share of
#                                               the damage dealt (blood)
#                     [:teleblock, ticks]
#                     [:poison, damage]         may poison, the first hit
#                                               of it that much (smoke)
#   autocast      - its buttons on the staff tab's autocast menus
#   targets       - :any, or :undead (Crumble Undead: never players)
#   god_cape      - the cape that, with Charge, raises a god spell's max hit
#
# Levels, runes and staffs are the 377 cache's: the client's spell buttons
# check them in scripts, and TestMagic checks this file against every one,
# and every autocast button against the spell it shows. Animations and
# graphics follow 2006Scape's MagicData (GPL-3.0), checked against the cache:
# each element's cast, missile and impact graphics are one set, told apart by
# their colours (Stun's impact is 175, Blood Rush's missile 372, where
# 2006Scape has others). Max hits, experience and effect durations are the
# commonly documented ones for the game of the time.

require 'java'
java_import 'org.apollo.game.model.Skill'

module Magic
  # A spell's missile: its graphic and the heights it leaves and reaches.
  Missile = Data.define(:graphic, :start_height, :end_height)

  # A staff a spell needs wielded, and how a message names it.
  Staff = Data.define(:ids, :name)

  # The families of spells that hit an area.
  AREA_FAMILIES = %i[burst barrage].freeze

  Spell = Data.define(:key, :name, :book, :family, :button, :level, :skills, :runes, :staff, :animation,
                      :cast_graphic, :missile, :release, :impact, :max_hit, :experience, :effect, :autocast,
                      :targets, :god_cape) do
    # Whether it deals damage (curses, Bind and Tele Block do not).
    def damaging?
      !max_hit.nil?
    end

    # Whether it hits those round its target too, in multi-way combat.
    def area?
      AREA_FAMILIES.include?(family)
    end
  end

  module Spells
    # Graphic heights: about chest height, and the ground.
    HIGH = 100
    LOW = 0

    # The cycle a missile leaves the caster on, after the cast animation's
    # wind-up, and Iban Blast's longer one.
    RELEASE = 51
    IBAN_RELEASE = 60

    # Most missiles fly from chest to chest.
    MISSILE_HEIGHTS = [43, 31].freeze

    def self.runes(**amounts)
      amounts.map { |rune, amount| [Runes.const_get(rune.upcase), amount] }.freeze
    end

    def self.spell(key, name, button, level, runes, animation, impact, max_hit, experience, family:, book: :modern,
                   skills: {}, staff: nil, cast: nil, missile: nil, heights: MISSILE_HEIGHTS, release: RELEASE,
                   effect: nil, autocast: [], targets: :any, god_cape: nil)
      Spell.new(key:, name:, book:, family:, button:, level:, skills: skills.freeze, runes:, staff:, animation:,
                cast_graphic: cast&.freeze, missile: missile && Missile.new(missile, *heights), release:,
                impact: impact.freeze, max_hit:, experience:, effect: effect&.freeze, autocast: autocast.freeze,
                targets:, god_cape:)
    end

    # A strike, bolt, blast or wave: an elemental missile. graphics are the
    # cast, missile and impact.
    def self.elemental(key, name, button, level, runes, graphics, max_hit, experience, autocast)
      family = key.to_s.split('_').last.to_sym
      cast, missile, impact = graphics
      spell(key, name, button, level, runes, family == :wave ? 727 : 711, [impact, HIGH], max_hit, experience,
            family:, cast: [cast, HIGH], missile:, autocast:)
    end

    # Confuse to Stun: no damage, a stat lowered.
    def self.curse(key, name, button, level, runes, animation, graphics, skill, fraction, experience, heights: MISSILE_HEIGHTS)
      cast, missile, impact = graphics
      spell(key, name, button, level, runes, animation, [impact, HIGH], nil, experience, family: :curse,
            cast: [cast, HIGH], missile:, heights:, effect: [:lower, skill, fraction])
    end

    # Bind, Snare and Entangle: held still, and some damage from the last two.
    def self.bind(key, name, button, level, runes, impact, max_hit, ticks, experience)
      spell(key, name, button, level, runes, 710, [impact, HIGH], max_hit, experience, family: :bind,
            cast: [177, HIGH], missile: 178, effect: [:freeze, ticks])
    end

    # A god spell: no missile, the god's strike on the target, with the god's
    # staff (and, with Charge, its cape).
    def self.god(key, name, button, runes, impact, staff, god_cape, effect)
      spell(key, name, button, 60, runes, 811, impact, 20, 35.0, family: :god, staff:, god_cape:, effect:)
    end

    # An Ancient Magicks spell. Rushes and blitzes fly; bursts and barrages
    # strike where the target stands.
    def self.ancient(key, name, button, level, runes, impact, max_hit, experience, effect, autocast, missile: nil,
                     heights: MISSILE_HEIGHTS, cast: nil)
      family = key.to_s.split('_').last.to_sym
      spell(key, name, button, level, runes, %i[rush blitz].include?(family) ? 1978 : 1979, impact, max_hit, experience,
            family:, book: :ancient, cast:, missile:, heights:, effect:, autocast: [autocast])
    end

    BOLT_GAUNTLETS = 777 # chaos gauntlets: bolts hit 3 harder

    ALL = [
      # strikes, bolts, blasts and waves; graphics are matched to each
      # element by their colours in the cache
      elemental(:wind_strike, 'Wind Strike', 1152, 1, runes(air: 1, mind: 1), [90, 91, 92], 2, 5.5, [1830]),
      elemental(:water_strike, 'Water Strike', 1154, 5, runes(water: 1, air: 1, mind: 1), [93, 94, 95], 4, 7.5, [1831]),
      elemental(:earth_strike, 'Earth Strike', 1156, 9, runes(earth: 2, air: 1, mind: 1), [96, 97, 98], 6, 9.5, [1832]),
      elemental(:fire_strike, 'Fire Strike', 1158, 13, runes(fire: 3, air: 2, mind: 1), [99, 100, 101], 8, 11.5, [1833]),
      elemental(:wind_bolt, 'Wind Bolt', 1160, 17, runes(air: 2, chaos: 1), [117, 118, 119], 9, 13.5, [1834]),
      elemental(:water_bolt, 'Water Bolt', 1163, 23, runes(water: 2, air: 2, chaos: 1), [120, 121, 122], 10, 16.5, [1835]),
      elemental(:earth_bolt, 'Earth Bolt', 1166, 29, runes(earth: 3, air: 2, chaos: 1), [123, 124, 125], 11, 19.5, [1836]),
      elemental(:fire_bolt, 'Fire Bolt', 1169, 35, runes(fire: 4, air: 3, chaos: 1), [126, 127, 128], 12, 22.5, [1837]),
      elemental(:wind_blast, 'Wind Blast', 1172, 41, runes(air: 3, death: 1), [132, 133, 134], 13, 25.5, [1838]),
      elemental(:water_blast, 'Water Blast', 1175, 47, runes(water: 3, air: 3, death: 1), [135, 136, 137], 14, 28.5, [1839]),
      elemental(:earth_blast, 'Earth Blast', 1177, 53, runes(earth: 4, air: 3, death: 1), [138, 139, 140], 15, 31.5, [1840]),
      elemental(:fire_blast, 'Fire Blast', 1181, 59, runes(fire: 5, air: 4, death: 1), [129, 130, 131], 16, 34.5, [1841]),
      elemental(:wind_wave, 'Wind Wave', 1183, 62, runes(air: 5, blood: 1), [158, 159, 160], 17, 36.0, [1842, 12053]),
      elemental(:water_wave, 'Water Wave', 1185, 65, runes(water: 7, air: 5, blood: 1), [161, 162, 163], 18, 37.5,
                [1843, 12054]),
      elemental(:earth_wave, 'Earth Wave', 1188, 70, runes(earth: 7, air: 5, blood: 1), [164, 165, 166], 19, 40.0,
                [1844, 12055]),
      elemental(:fire_wave, 'Fire Wave', 1189, 75, runes(fire: 7, air: 5, blood: 1), [155, 156, 157], 20, 42.5,
                [1845, 12056]),

      # curses: a stat lowered by 5% (the first three) or 10%
      curse(:confuse, 'Confuse', 1153, 3, runes(water: 3, earth: 2, body: 1), 716, [102, 103, 104], Skill::ATTACK, 0.05, 13.0),
      curse(:weaken, 'Weaken', 1157, 11, runes(water: 3, earth: 2, body: 1), 716, [105, 106, 107], Skill::STRENGTH, 0.05, 21.0),
      curse(:curse, 'Curse', 1161, 19, runes(water: 2, earth: 3, body: 1), 716, [108, 109, 110], Skill::DEFENCE, 0.05, 29.0),
      curse(:vulnerability, 'Vulnerability', 1542, 66, runes(earth: 5, water: 5, soul: 1), 729, [167, 168, 169],
            Skill::DEFENCE, 0.1, 76.0),
      curse(:enfeeble, 'Enfeeble', 1543, 73, runes(earth: 8, water: 8, soul: 1), 729, [170, 171, 172], Skill::STRENGTH,
            0.1, 83.0),
      curse(:stun, 'Stun', 1562, 80, runes(earth: 12, water: 12, soul: 1), 729, [173, 174, 175], Skill::ATTACK, 0.1, 90.0,
            heights: [25, 10]),

      # binds: held 8, 16 or 24 ticks (about 5, 10 and 15 seconds)
      bind(:bind, 'Bind', 1572, 20, runes(earth: 3, water: 3, nature: 2), 181, nil, 8, 30.0),
      bind(:snare, 'Snare', 1582, 50, runes(earth: 4, water: 4, nature: 3), 180, 3, 16, 60.0),
      bind(:entangle, 'Entangle', 1592, 79, runes(earth: 5, water: 5, nature: 4), 179, 5, 24, 89.0),

      # god spells, cast with the god's staff
      god(:saradomin_strike, 'Saradomin Strike', 1190, runes(fire: 2, blood: 2, air: 4), [76, HIGH],
          Staff.new([2415], 'a Saradomin staff'), 2412, [:drain_prayer, 1]),
      god(:claws_of_guthix, 'Claws of Guthix', 1191, runes(fire: 1, blood: 2, air: 4), [77, HIGH],
          Staff.new([2416], 'a Guthix staff'), 2413, [:lower, Skill::DEFENCE, 0.05]),
      god(:flames_of_zamorak, 'Flames of Zamorak', 1192, runes(fire: 4, blood: 2, air: 1), [78, LOW],
          Staff.new([2417], 'a Zamorak staff'), 2414, [:lower, Skill::MAGIC, 0.05]),

      spell(:crumble_undead, 'Crumble Undead', 1171, 39, runes(earth: 2, air: 2, chaos: 1), 724, [147, HIGH], 15, 24.5,
            family: :crumble, cast: [145, HIGH], missile: 146, autocast: [12052], targets: :undead),
      spell(:iban_blast, 'Iban Blast', 1539, 50, runes(fire: 5, death: 1), 708, [89, HIGH], 25, 30.0, family: :iban,
            staff: Staff.new([1409], "Iban's staff"), cast: [87, HIGH], missile: 88, release: IBAN_RELEASE),
      spell(:magic_dart, 'Magic Dart', 12037, 50, runes(death: 1, mind: 4), 1576, [329, HIGH],
            ->(magic) { 10 + magic / 10 }, 30.0, family: :dart, skills: { Skill::SLAYER => 55 },
            staff: Staff.new([4170], "a Slayer's staff"), cast: [327, HIGH], missile: 328, autocast: [12051]),
      # held off teleporting for 500 ticks (5 minutes); see Combat::Magic
      spell(:tele_block, 'Tele Block', 12445, 85, runes(law: 1, chaos: 1, death: 1), 1819, [345, LOW], nil, 80.0,
            family: :teleblock, missile: 344, effect: [:teleblock, 500]),

      # Ancient Magicks: smoke poisons, shadow lowers Attack, blood heals the
      # caster, ice freezes (8, 16, 24 and 32 ticks)
      ancient(:smoke_rush, 'Smoke Rush', 12939, 50, runes(chaos: 2, death: 2, fire: 1, air: 1), [385, HIGH], 13, 30.0,
              [:poison, 2], 13189, missile: 384, heights: [35, 20]),
      ancient(:shadow_rush, 'Shadow Rush', 12987, 52, runes(chaos: 2, death: 2, air: 1, soul: 1), [379, LOW], 14, 31.0,
              [:lower, Skill::ATTACK, 0.1], 13241, missile: 378, heights: [38, 28]),
      ancient(:blood_rush, 'Blood Rush', 12901, 56, runes(chaos: 2, death: 2, blood: 1), [373, LOW], 15, 33.0,
              [:heal, 0.25], 13147, missile: 372),
      ancient(:ice_rush, 'Ice Rush', 12861, 58, runes(chaos: 2, death: 2, water: 2), [361, LOW], 16, 34.0, [:freeze, 8],
              6162, missile: 360, heights: [15, 10]),
      ancient(:smoke_burst, 'Smoke Burst', 12963, 62, runes(chaos: 4, death: 2, fire: 2, air: 2), [389, HIGH], 17, 36.0,
              [:poison, 2], 13215),
      ancient(:shadow_burst, 'Shadow Burst', 13011, 64, runes(chaos: 4, death: 2, air: 2, soul: 2), [382, LOW], 18, 37.0,
              [:lower, Skill::ATTACK, 0.1], 13267),
      ancient(:blood_burst, 'Blood Burst', 12919, 68, runes(chaos: 4, death: 2, blood: 2), [376, LOW], 21, 39.0,
              [:heal, 0.25], 13167),
      ancient(:ice_burst, 'Ice Burst', 12881, 70, runes(chaos: 4, death: 2, water: 4), [363, LOW], 22, 40.0, [:freeze, 16],
              13125),
      ancient(:smoke_blitz, 'Smoke Blitz', 12951, 74, runes(death: 2, blood: 2, fire: 2, air: 2), [387, HIGH], 23, 42.0,
              [:poison, 4], 13202, missile: 386, heights: [38, 28]),
      ancient(:shadow_blitz, 'Shadow Blitz', 12999, 76, runes(death: 2, blood: 2, air: 2, soul: 2), [381, LOW], 24, 43.0,
              [:lower, Skill::ATTACK, 0.15], 13254, missile: 380, heights: [25, 15]),
      ancient(:blood_blitz, 'Blood Blitz', 12911, 80, runes(death: 2, blood: 4), [375, LOW], 25, 45.0, [:heal, 0.25], 13158,
              missile: 374, heights: [25, 10]),
      ancient(:ice_blitz, 'Ice Blitz', 12871, 82, runes(death: 2, blood: 2, water: 3), [367, LOW], 26, 46.0, [:freeze, 24],
              13114, cast: [366, LOW]),
      ancient(:smoke_barrage, 'Smoke Barrage', 12975, 86, runes(death: 4, blood: 2, fire: 4, air: 4), [391, HIGH], 27,
              48.0, [:poison, 4], 13228),
      ancient(:shadow_barrage, 'Shadow Barrage', 13023, 88, runes(death: 4, blood: 2, air: 4, soul: 3), [383, LOW], 28,
              49.0, [:lower, Skill::ATTACK, 0.15], 13280),
      ancient(:blood_barrage, 'Blood Barrage', 12929, 92, runes(death: 4, blood: 4, soul: 1), [377, LOW], 29, 51.0,
              [:heal, 0.25], 13178),
      ancient(:ice_barrage, 'Ice Barrage', 12891, 94, runes(death: 4, blood: 2, water: 6), [369, LOW], 30, 52.0,
              [:freeze, 32], 13136),
    ].freeze

    # Charge: cast on the caster, not a target. For CHARGE_TICKS a god spell
    # cast wearing its god's cape hits up to CHARGED_GOD_MAX_HIT.
    CHARGE = spell(:charge, 'Charge', 1193, 80, runes(fire: 3, blood: 3, air: 3), 811, nil, nil, 180.0,
                   family: :charge, cast: [301, HIGH])
    CHARGE_TICKS = 600
    CHARGED_GOD_MAX_HIT = 30

    BY_KEY = ALL.to_h { |spell| [spell.key, spell] }.freeze
    BY_BUTTON = ALL.to_h { |spell| [spell.button, spell] }.freeze
    BY_AUTOCAST_BUTTON = ALL.each_with_object({}) do |spell, buttons|
      spell.autocast.each { |button| buttons[button] = spell }
    end.freeze

    module_function

    # The combat spell cast with a spellbook button, or nil.
    def for_button(button)
      BY_BUTTON[button]
    end

    # The spell an autocast menu button chooses, or nil.
    def for_autocast_button(button)
      BY_AUTOCAST_BUTTON[button]
    end

    def find(key)
      BY_KEY[key]
    end
  end
end
