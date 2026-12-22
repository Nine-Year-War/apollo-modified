# Spells cast on what a player carries: alchemy, superheating, enchanting
# jewellery, and bones turned into fruit.
#
# Each takes its runes and what it is cast on, and gives what it makes, in one
# step or not at all (Items.exchange).

require 'java'
java_import 'org.apollo.game.model.EquipmentConstants'
java_import 'org.apollo.game.model.Item'
java_import 'org.apollo.game.model.Skill'
java_import 'org.apollo.game.model.def.ItemDefinition'
java_import 'org.apollo.game.model.def.UntradeableItems'

module Magic
  module Items
    COINS = 995
    ALREADY_GOLD = 'Coins are already made of gold.'
    NOT_ALCHEMY = "You can't turn that item into gold."
    NO_ROOM = 'You do not have enough space in your inventory.'

    NOT_JEWELLERY = "This spell can't be cast on that item."

    BONES = 526
    NO_BONES = "You aren't holding any bones!"

    # What ore becomes when superheated: what it takes ([[id, amount], ...]),
    # the bar, and the Smithing level and experience.
    Smelting = Data.define(:ores, :bar, :level, :experience)

    COPPER = 436
    TIN = 438
    IRON = 440
    COAL = 453
    GOLD_BAR = 2357

    SMELTINGS = [
      Smelting.new([[COPPER, 1], [TIN, 1]], 2349, 1, 6.2),  # bronze
      Smelting.new([[IRON, 1], [COAL, 2]], 2353, 30, 17.5), # steel: ahead of iron, when there is coal for it
      Smelting.new([[IRON, 1]], 2351, 15, 12.5),            # iron
      Smelting.new([[442, 1]], 2355, 20, 13.7),             # silver
      Smelting.new([[444, 1]], GOLD_BAR, 40, 22.5),         # gold
      Smelting.new([[447, 1], [COAL, 4]], 2359, 50, 30.0),  # mithril
      Smelting.new([[449, 1], [COAL, 6]], 2361, 70, 37.5),  # adamantite
      Smelting.new([[451, 1], [COAL, 8]], 2363, 85, 50.0),  # runite
    ].freeze

    # The ways to smelt each ore, best first. Coal is not smelted by itself.
    BY_ORE = SMELTINGS.each_with_object({}) do |smelting, by_ore|
      smelting.ores.each { |ore, _amount| (by_ore[ore] ||= []) << smelting unless ore == COAL }
    end.freeze

    NOT_ORE = 'You need to cast superheat item on ore.'
    NEEDS_ORES = 'You need %s to make %s.'
    NEEDS_SMITHING = 'You need a Smithing level of %d to smelt that ore.'

    # Goldsmith gauntlets: more experience for gold.
    GOLDSMITH_GAUNTLETS = 776
    GOLDSMITH_EXPERIENCE = 56.2

    module_function

    # Changes what a player carries, for a spell: the block changes the
    # inventory and returns whether it could, and the runes are then used up.
    # Either all of it happens or none does. Returns whether it did; the
    # player is told if they were a rune short, which they can be when the
    # item was itself a rune.
    def exchange(player, spell)
      inventory = player.inventory
      missing = nil
      done = inventory.transact do
        next false unless yield(inventory)

        missing = Runes.missing(player, spell.runes)
        Utility.pay(player, spell) if missing.nil?
        missing.nil?
      end
      player.send_message format(NOT_ENOUGH_RUNES, Runes.name(missing)) if missing
      done
    end

    # Turns one of an item into a share of its value in coins.
    def alchemy(player, spell, slot)
      item = player.inventory.get(slot)
      return player.send_message(ALREADY_GOLD) if item.id == COINS
      return player.send_message(NOT_ALCHEMY) if UntradeableItems.contains(ItemDefinition.note_to_item(item.id))

      _, share, whole = spell.effect
      coins = item.definition.value * share / whole
      return player.send_message(NO_ROOM) unless room_for_coins?(player.inventory, item, coins)

      done = exchange(player, spell) do |inventory|
        inventory.set(slot, item.amount > 1 ? Item.new(item.id, item.amount - 1) : nil)
        coins.zero? or inventory.add(COINS, coins).zero?
      end
      cast(player, spell) if done
    end

    # Whether an inventory has room for coins once one of an item has gone.
    def room_for_coins?(inventory, item, coins)
      held = inventory.get_amount(COINS)
      return held + coins <= java.lang.Integer::MAX_VALUE if held.positive?

      coins.zero? or item.amount == 1 or inventory.free_slots.positive?
    end

    # Makes a bar of an ore and what goes with it.
    def superheat(player, spell, slot)
      ways = BY_ORE[player.inventory.get(slot).id]
      return player.send_message(NOT_ORE) if ways.nil?

      level = player.skill_set.get_skill(Skill::SMITHING).current_level
      smelting = ways.find { |way| level >= way.level and carried?(player.inventory, way.ores) }
      return player.send_message(smelting_refusal(ways.last, level)) if smelting.nil?

      done = exchange(player, spell) do |inventory|
        smelting.ores.all? { |ore, amount| inventory.take(ore, amount) == amount } and inventory.add(smelting.bar, 1).zero?
      end
      return unless done

      cast(player, spell)
      player.skill_set.add_experience(Skill::SMITHING, smelting_experience(player, smelting))
    end

    def carried?(inventory, items)
      items.all? { |id, amount| inventory.get_amount(id) >= amount }
    end

    def smelting_refusal(smelting, level)
      return format(NEEDS_SMITHING, smelting.level) if level < smelting.level

      ores = smelting.ores.map { |ore, amount| "#{amount} #{ItemDefinition.for_id(ore).name.downcase}" }.join(' and ')
      format(NEEDS_ORES, ores, "a #{ItemDefinition.for_id(smelting.bar).name.downcase}")
    end

    def smelting_experience(player, smelting)
      gauntlets = player.equipment.get(EquipmentConstants::HANDS)&.id == GOLDSMITH_GAUNTLETS
      smelting.bar == GOLD_BAR && gauntlets ? GOLDSMITH_EXPERIENCE : smelting.experience
    end

    # Turns a piece of jewellery into its enchanted form.
    def enchant(player, spell, slot)
      enchanted = spell.effect[1][player.inventory.get(slot).id]
      return player.send_message(NOT_JEWELLERY) if enchanted.nil?

      done = exchange(player, spell) { |inventory| inventory.set(slot, Item.new(enchanted)) }
      cast(player, spell) if done
    end

    # Turns every bone a player carries into fruit.
    def bones_to(player, spell)
      return player.send_message(NO_BONES) unless player.inventory.contains(BONES)

      fruit = Item.new(spell.effect[1])
      done = exchange(player, spell) do |inventory|
        (0...inventory.capacity).each { |slot| inventory.set(slot, fruit) if inventory.get(slot)&.id == BONES }
        true
      end
      cast(player, spell) if done
    end

    # A spell has been cast: it breaks off whatever its caster was doing.
    def cast(player, spell)
      player.stop_action
      Utility.finish(player, spell)
      Utility.back_to_spellbook(player)
    end
  end

  Utility.effect(:alchemy) { |player, spell, slot| Items.alchemy(player, spell, slot) }
  Utility.effect(:superheat) { |player, spell, slot| Items.superheat(player, spell, slot) }
  Utility.effect(:enchant) { |player, spell, slot| Items.enchant(player, spell, slot) }
  Utility.effect(:bones_to) { |player, spell| Items.bones_to(player, spell) }
end
