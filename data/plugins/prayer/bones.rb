# Burying bones: the "Bury" option on bones in the inventory, for Prayer
# experience.
#
# Burying takes the bones from their slot, plays the kneeling animation and
# gives the experience at once; the next bones can be buried two ticks later.

require 'java'
java_import 'org.apollo.game.model.Animation'
java_import 'org.apollo.game.model.Skill'

module Prayer
  module Bones
    # The Prayer experience for burying each kind of bones.
    EXPERIENCE = {
      526 => 4.5, 2530 => 4.5, # bones
      528 => 4.5,              # burnt bones
      2859 => 4.5,             # wolf bones
      3179 => 5.0, 3180 => 5.0, 3181 => 5.0, 3182 => 5.0, 3183 => 5.0, 3185 => 5.0, 3186 => 5.0, # monkey bones
      530 => 5.3,              # bat bones
      532 => 15.0,             # big bones
      3125 => 15.0,            # jogre bones
      4812 => 22.5,            # zogre bones
      3123 => 25.0,            # shaikahan bones
      534 => 30.0,             # babydragon bones
      6812 => 50.0,            # wyvern bones
      536 => 72.0,             # dragon bones
      4830 => 84.0,            # fayrg bones
      4832 => 96.0,            # raurg bones
      6729 => 125.0,           # dagannoth bones
      4834 => 140.0,           # ourg bones
    }.freeze

    # The inventory interface, whose first item option is "Bury" for bones.
    INVENTORY = 3214

    BURY_ANIMATION = 827

    # Ticks between burials.
    BURY_DELAY = 2

    # The player attribute holding the tick they may next bury on.
    NEXT_BURY_TICK = 'prayer.next_bury_tick'

    module_function

    # Buries the bones in an inventory slot, if they are there and the player
    # is not still burying the last.
    def bury(player, slot, id)
      experience = EXPERIENCE[id]
      return if experience.nil? or player.inventory.get(slot)&.id != id

      now = World.world.tick
      return if (player.get_attribute(NEXT_BURY_TICK) || 0) > now
      return if defined?(Combat) and Combat.dying?(player)

      player.set_attribute(NEXT_BURY_TICK, now + BURY_DELAY)
      player.inventory.reset(slot)
      player.play_animation Animation.new(BURY_ANIMATION)
      player.send_message 'You dig a hole in the ground...'
      player.skill_set.add_experience(Skill::PRAYER, experience)
      player.send_message 'You bury the bones.'
    end
  end
end

# Registered on ItemActionEvent, not FirstItemActionEvent: events go to the
# chain of their most specific class that has one, so a FirstItemActionEvent
# chain would hide the ItemActionEvent chain the bank's Withdraw and Deposit
# options use.
on :event, :item_action do |ctx, player, event|
  if event.option == 1 and event.interface_id == Prayer::Bones::INVENTORY
    Prayer::Bones.bury(player, event.slot, event.id)
  end
end
