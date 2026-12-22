# Antipoison: the potions that cure poison and keep it off for a while
# (poison.rb). Each dose drunk leaves the next smaller potion, the last an
# empty vial.

require 'java'
java_import 'org.apollo.game.model.Animation'
java_import 'org.apollo.game.model.Item'

module Combat
  module Antipoison
    # Each potion: its name in messages, its ids from four doses to one, and
    # how many periods of 18 seconds a dose keeps poison off for (a minute and
    # a half, 6, 9 and 12 minutes).
    Potion = Data.define(:name, :doses, :immunity)

    POTIONS = [
      Potion.new('antipoison', [2446, 175, 177, 179], 5),
      Potion.new('superantipoison', [2448, 181, 183, 185], 20),
      Potion.new('antidote+', [5943, 5945, 5947, 5949], 30),
      Potion.new('antidote++', [5952, 5954, 5956, 5958], 40),
    ].freeze

    BY_ID = POTIONS.each_with_object({}) { |potion, ids| potion.doses.each { |id| ids[id] = potion } }.freeze

    EMPTY_VIAL = 229

    # The inventory's interface, and the potions' first option, "Drink".
    INVENTORY = 3214
    DRINK_OPTION = 1

    DRINK_ANIMATION = 829
    DRINK_TICKS = 3

    # The player attribute holding the tick they may next drink.
    NEXT_DRINK_TICK = 'combat.next_drink_tick'

    module_function

    # A player drinks a dose of the potion in an inventory slot.
    def drink(player, slot, id)
      potion = BY_ID[id]
      return if potion.nil? or player.inventory.get(slot)&.id != id or Combat.dying?(player)
      return if State.get(player, NEXT_DRINK_TICK, 0) > Combat.tick

      State.set(player, NEXT_DRINK_TICK, Combat.tick + DRINK_TICKS)
      left = potion.doses.size - potion.doses.index(id) - 1
      player.inventory.set(slot, Item.new(left.zero? ? EMPTY_VIAL : potion.doses[-left]))
      player.play_animation Animation.new(DRINK_ANIMATION)
      player.send_message "You drink some of your #{potion.name} potion."
      player.send_message left.zero? ? 'You have finished your potion.' : "You have #{left} dose#{'s' if left > 1} of potion left."
      Poison.protect(player, potion.immunity)
    end
  end
end

on :event, :item_option do |ctx, player, event|
  if event.option == Combat::Antipoison::DRINK_OPTION and event.interface_id == Combat::Antipoison::INVENTORY
    Combat::Antipoison.drink(player, event.slot, event.id)
  end
end
