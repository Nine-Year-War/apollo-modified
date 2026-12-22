# The spells that are not cast in a fight: teleports, alchemy, enchanting,
# superheating, Telekinetic Grab, charging orbs, Bones to Bananas and Peaches.
# What each needs is here; what each does is in the script named after it.
#
# A UtilitySpell has what every spell has (see spells.rb), and:
#
#   target - what it is cast on, which decides the event it arrives by:
#              :self        a click on its button
#              :item        an item carried
#              :ground_item an item on the ground
#              :object      an object on the map
#              :player      another player
#   items  - what it uses up besides runes: [[id, amount], ...]
#   ticks  - how long until its caster can cast another of these spells
#   effect - what it does: the name of an effect, which a script gives a
#            block to (Utility.effect), then its details
#
# Utility.cast checks everything common to them (the caster is free to act,
# and has the spellbook, level, runes and items) and calls the effect. The
# effect checks its target, and only then uses anything up: what changes
# hands does so in one step or not at all (Inventory#transact), so a cast
# that fails costs nothing and one that works cannot be paid for twice.
#
# Levels, runes and items are the 377 cache's, which TestUtilitySpells checks
# every one of these against. Experience is the commonly documented for the
# game of the time; animations, graphics and timings follow 2006Scape
# (GPL-3.0).

require 'java'
java_import 'org.apollo.game.action.Action'
java_import 'org.apollo.game.event.impl.SelectTabEvent'
java_import 'org.apollo.game.model.Animation'
java_import 'org.apollo.game.model.Graphic'
java_import 'org.apollo.game.model.Position'
java_import 'org.apollo.game.model.Skill'

module Magic
  UtilitySpell = Data.define(:key, :name, :book, :button, :level, :runes, :items, :experience, :animation, :graphic,
                             :ticks, :target, :effect) do
    # None needs another skill or a staff.
    def skills
      Utility::NO_SKILLS
    end

    def staff
      nil
    end
  end

  module Utility
    NO_SKILLS = {}.freeze

    UNPOWERED_ORB = 567
    BANANA = 1963
    PEACH = 6883

    # The names of the items spells use up, in messages.
    ITEM_NAMES = { UNPOWERED_ORB => 'an unpowered orb', BANANA => 'a banana' }.freeze
    NEEDS_ITEM = 'You need %s to cast this spell.'

    # What each level of Enchant makes of each piece of jewellery, and its
    # animation and graphic. (Ruby and dragonstone necklaces and the like have
    # nothing to become yet in this cache.)
    ENCHANTMENTS = [
      # sapphire: ring of recoil, amulet of magic, games necklace
      [7, 17.5, { water: 1, cosmic: 1 }, { 1637 => 2550, 1694 => 1727, 1656 => 3853 }, 719, 114],
      # emerald: ring of dueling, amulet of defence, binding necklace
      [27, 37.0, { air: 3, cosmic: 1 }, { 1639 => 2552, 1696 => 1729, 1658 => 5521 }, 719, 114],
      # ruby: ring of forging, amulet of strength
      [49, 59.0, { fire: 5, cosmic: 1 }, { 1641 => 2568, 1698 => 1725 }, 720, 115],
      # diamond: ring of life, amulet of power
      [57, 67.0, { earth: 10, cosmic: 1 }, { 1643 => 2570, 1700 => 1731 }, 720, 115],
      # dragonstone: ring of wealth, amulet of glory
      [68, 78.0, { water: 15, earth: 15, cosmic: 1 }, { 1645 => 2572, 1702 => 1704 }, 721, 116],
      # onyx: ring of stone, amulet of fury
      [87, 97.0, { fire: 20, earth: 20, cosmic: 1 }, { 6575 => 6583, 6581 => 6585 }, 721, 452],
    ].freeze
    ENCHANT_BUTTONS = [1155, 1165, 1176, 1180, 1187, 6003].freeze

    def self.spell(key, name, button, level, runes, experience, target, effect, animation: nil, graphic: nil,
                   items: [], ticks: 3, book: :modern)
      UtilitySpell.new(key:, name:, book:, button:, level:, runes: Spells.runes(**runes), items: items.freeze,
                       experience:, animation:, graphic: graphic&.freeze, ticks:, target:, effect: effect.freeze)
    end

    # A teleport from the modern spellbook or, with book: :ancient, Ancient
    # Magicks. How each looks is in teleports.rb.
    def self.teleport(key, name, button, level, runes, experience, x, y, height = 0, **options)
      spell(key, name, button, level, runes, experience, :self, [:teleport, Position.new(x, y, height)], **options)
    end

    def self.teleother(key, place, button, level, runes, experience, x, y)
      spell(key, "Teleother #{place}", button, level, runes, experience, :player,
            [:teleother, Position.new(x, y, 0), place], animation: 1818, graphic: [343, Spells::LOW], ticks: 5)
    end

    # Charging an orb at an obelisk: an object, and what the orb becomes.
    def self.charge_orb(key, name, button, level, runes, experience, obelisk, orb, graphic)
      spell(key, name, button, level, { cosmic: 3, **runes }, experience, :object, [:charge_orb, obelisk, orb],
            items: [[UNPOWERED_ORB, 1]], animation: 726, graphic: [graphic, Spells::HIGH])
    end

    ALL = [
      teleport(:varrock_teleport, 'Varrock Teleport', 1164, 25, { fire: 1, air: 3, law: 1 }, 35.0, 3213, 3424),
      teleport(:lumbridge_teleport, 'Lumbridge Teleport', 1167, 31, { earth: 1, air: 3, law: 1 }, 41.0, 3222, 3218),
      teleport(:falador_teleport, 'Falador Teleport', 1170, 37, { water: 1, air: 3, law: 1 }, 48.0, 2965, 3379),
      teleport(:camelot_teleport, 'Camelot Teleport', 1174, 45, { air: 5, law: 1 }, 55.5, 2757, 3478),
      teleport(:ardougne_teleport, 'Ardougne Teleport', 1540, 51, { water: 2, law: 2 }, 61.0, 2662, 3305),
      # The game lands on the Watchtower's top floor (2549, 3112, 2) and an
      # upper level of Ape Atoll's temple (2797, 2799, 1). Until ladders can be
      # climbed nobody could leave either, so these are the ground below.
      teleport(:watchtower_teleport, 'Watchtower Teleport', 1541, 58, { earth: 2, law: 2 }, 68.0, 2549, 3112),
      teleport(:trollheim_teleport, 'Trollheim Teleport', 7455, 61, { fire: 2, law: 2 }, 68.0, 2892, 3679),
      teleport(:ape_atoll_teleport, 'Teleport to Ape Atoll', 18470, 64, { fire: 2, water: 2, law: 2 }, 74.0, 2796, 2802,
               items: [[BANANA, 1]]),

      teleport(:paddewwa_teleport, 'Paddewwa Teleport', 13035, 54, { law: 2, fire: 1, air: 1 }, 64.0, 3098, 9884,
               book: :ancient),
      teleport(:senntisten_teleport, 'Senntisten Teleport', 13045, 60, { law: 2, soul: 1 }, 70.0, 3322, 3336,
               book: :ancient),
      teleport(:kharyrll_teleport, 'Kharyrll Teleport', 13053, 66, { law: 2, blood: 1 }, 76.0, 3493, 3472,
               book: :ancient),
      teleport(:lassar_teleport, 'Lassar Teleport', 13061, 72, { law: 2, water: 4 }, 82.0, 3006, 3471, book: :ancient),
      teleport(:dareeyak_teleport, 'Dareeyak Teleport', 13069, 78, { law: 2, fire: 3, air: 2 }, 88.0, 2966, 3697,
               book: :ancient),
      teleport(:carrallangar_teleport, 'Carrallangar Teleport', 13079, 84, { law: 2, soul: 2 }, 94.0, 3157, 3669,
               book: :ancient),
      teleport(:annakarl_teleport, 'Annakarl Teleport', 13087, 90, { law: 2, blood: 2 }, 100.0, 3286, 3884,
               book: :ancient),
      teleport(:ghorrock_teleport, 'Ghorrock Teleport', 13095, 96, { law: 2, water: 8 }, 106.0, 2977, 3873,
               book: :ancient),

      teleother(:teleother_lumbridge, 'Lumbridge', 12425, 74, { soul: 1, law: 1, earth: 1 }, 84.0, 3222, 3218),
      teleother(:teleother_falador, 'Falador', 12435, 82, { soul: 1, law: 1, water: 1 }, 92.0, 2965, 3379),
      teleother(:teleother_camelot, 'Camelot', 12455, 90, { soul: 2, law: 1 }, 100.0, 2757, 3478),

      # an item's value in coins, 2/5 or 3/5 of it
      spell(:low_alchemy, 'Low Level Alchemy', 1162, 21, { fire: 3, nature: 1 }, 31.0, :item, [:alchemy, 2, 5],
            animation: 712, graphic: [112, Spells::HIGH]),
      spell(:high_alchemy, 'High Level Alchemy', 1178, 55, { fire: 5, nature: 1 }, 65.0, :item, [:alchemy, 3, 5],
            animation: 713, graphic: [113, Spells::HIGH], ticks: 5),
      spell(:superheat, 'Superheat Item', 1173, 43, { fire: 4, nature: 1 }, 53.0, :item, [:superheat], animation: 722,
            graphic: [148, Spells::HIGH]),
      *ENCHANT_BUTTONS.zip(ENCHANTMENTS).map.with_index(1) do |(button, enchantment), number|
        level, experience, runes, items, animation, graphic = enchantment
        spell(:"enchant_#{number}", "Enchant Lvl-#{number} Jewelry", button, level, runes, experience, :item,
              [:enchant, items.freeze], animation:, graphic: [graphic, Spells::HIGH])
      end,

      spell(:bones_to_bananas, 'Bones to Bananas', 1159, 15, { earth: 2, water: 2, nature: 1 }, 25.0, :self,
            [:bones_to, BANANA], animation: 722, graphic: [141, Spells::HIGH]),
      spell(:bones_to_peaches, 'Bones to Peaches', 15877, 60, { nature: 2, water: 4, earth: 4 }, 35.5, :self,
            [:bones_to, PEACH], animation: 722, graphic: [311, Spells::HIGH]),

      spell(:telekinetic_grab, 'Telekinetic Grab', 1168, 33, { air: 1, law: 1 }, 43.0, :ground_item, [:grab],
            animation: 728, graphic: [142, Spells::HIGH]),

      charge_orb(:charge_water_orb, 'Charge Water Orb', 1179, 56, { water: 30 }, 66.0, 2151, 571, 149),
      charge_orb(:charge_earth_orb, 'Charge Earth Orb', 1182, 60, { earth: 30 }, 70.0, 2150, 575, 151),
      charge_orb(:charge_fire_orb, 'Charge Fire Orb', 1184, 63, { fire: 30 }, 73.0, 2153, 569, 152),
      charge_orb(:charge_air_orb, 'Charge Air Orb', 1186, 66, { air: 30 }, 76.0, 2152, 573, 150),
    ].freeze

    BY_KEY = ALL.to_h { |spell| [spell.key, spell] }.freeze
    BY_BUTTON = ALL.to_h { |spell| [spell.button, spell] }.freeze

    # The player attribute holding the tick they may next cast one of these.
    NEXT_CAST_TICK = 'magic.next_cast_tick'

    # What the effects do, by name.
    @effects = {}

    module_function

    # Says what an effect does: the block is called with the caster, the spell
    # and what it was cast on (the event's: see the handlers at the end).
    def effect(name, &block)
      raise ArgumentError, "there is already an effect #{name}" if @effects.key?(name)

      @effects[name] = block
    end

    def effect?(name)
      @effects.key?(name)
    end

    def find(key)
      BY_KEY[key]
    end

    # The spell with a spellbook button, if it is one cast on that kind of
    # target; otherwise nil.
    def for_button(button, target)
      spell = BY_BUTTON[button]
      spell if spell&.target == target
    end

    # A player casts a spell, on what the event says.
    def cast(player, spell, *target)
      return unless free?(player)

      refusal = refusal(player, spell)
      return player.send_message(refusal) if refusal

      @effects.fetch(spell.effect.first).call(player, spell, *target)
    end

    # Whether a player can cast now: alive, not busy with something they
    # cannot break off, and done with the last spell. A click too soon is
    # ignored, as the game does.
    def free?(player)
      not player.dead? and not player.busy? and
        (player.get_attribute(NEXT_CAST_TICK) || 0) <= World.world.tick
    end

    # Why a player cannot cast a spell now, or nil if they can.
    def refusal(player, spell)
      refusal = Magic.refusal(player, spell)
      return refusal if refusal

      item, = spell.items.find { |id, amount| player.inventory.get_amount(id) < amount }
      format(NEEDS_ITEM, ITEM_NAMES.fetch(item)) if item
    end

    # Uses up what a spell needs.
    def pay(player, spell)
      Magic.use_runes(player, spell)
      spell.items.each { |id, amount| player.inventory.take(id, amount) }
    end

    # A spell has been cast: its animation and graphic, its experience, and
    # the wait until the next.
    def finish(player, spell)
      player.set_attribute(NEXT_CAST_TICK, World.world.tick + spell.ticks)
      player.play_animation Animation.new(spell.animation) if spell.animation
      player.play_graphic Graphic.new(spell.graphic[0], 0, spell.graphic[1]) if spell.graphic
      player.skill_set.add_experience(Skill::MAGIC, spell.experience)
    end

    # Shows the magic tab again, after the client turned to the inventory for
    # the player to choose an item.
    def back_to_spellbook(player)
      player.send SelectTabEvent.new(Spellbooks::MAGIC_TAB)
    end
  end

  # Casting at something some way off: the client walks the player towards
  # it, and they stop and cast as soon as it is in range and in sight, as
  # with the spells of a fight.
  class CastFromAfar < Action
    # How far spells reach.
    RANGE = 10

    CANT_REACH = "I can't reach that!"

    attr_reader :spell, :target

    # The target is anything with a position; the block casts the spell.
    def initialize(player, spell, target, &cast)
      super(1, true, player)
      @spell = spell
      @target = target
      @cast = cast
    end

    def execute
      player = character
      # where this tick's step takes them (movement comes after actions)
      from = player.walking_queue.next_position
      if in_reach?(from, @target.position)
        player.walking_queue.stop_after_next_move
        stop
        @cast.call(from)
      elsif player.walking_queue.size.zero?
        stop
        player.send_message CANT_REACH
      end
    end

    def in_reach?(from, to)
      from.height == to.height and [(from.x - to.x).abs, (from.y - to.y).abs].max <= RANGE and
        World.world.collision_map.has_line_of_sight(from.x, from.y, from.height, to.x, to.y)
    end

    def equals(other)
      other.is_a?(CastFromAfar) and other.spell == @spell and other.target == @target
    end
  end
end

on :event, :button do |ctx, player, event|
  spell = Magic::Utility.for_button(event.interface_id, :self)
  Magic::Utility.cast(player, spell) if spell
end

on :event, :magic_on_item do |ctx, player, event|
  spell = Magic::Utility.for_button(event.spell_id, :item)
  Magic::Utility.cast(player, spell, event.slot) if spell
end

on :event, :magic_on_player do |ctx, player, event|
  spell = Magic::Utility.for_button(event.spell_id, :player)
  target = spell && World.world.player_repository.get(event.index)
  Magic::Utility.cast(player, spell, target) if target and target != player
end

on :event, :magic_on_ground_item do |ctx, player, event|
  spell = Magic::Utility.for_button(event.spell_id, :ground_item)
  Magic::Utility.cast(player, spell, event.id, Position.new(event.x, event.y, player.position.height)) if spell
end

on :event, :magic_on_object do |ctx, player, event|
  spell = Magic::Utility.for_button(event.spell_id, :object)
  Magic::Utility.cast(player, spell, event.id, Position.new(event.x, event.y, player.position.height)) if spell
end
