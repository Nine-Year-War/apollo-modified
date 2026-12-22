# Autocasting: a staff's combat tab lets a player choose a combat spell that
# their attacks then cast, instead of hitting with the staff.
#
# The staff tab (interface 328, the 377 cache's) has, under its three
# stances, an "Attack with" box with the spell's name and a "Choose Spell"
# button. Client config 108 draws them: 0 no spell chosen (greyed), 2 a
# spell chosen, 3 chosen and autocasting (the box lit). The box and the
# stance buttons are one group: autocasting sets config 43 to -1, so no
# stance is lit, and clicking a stance (the client lights it) goes back to
# fighting with the staff, the spell kept for the box to switch back on.
#
# "Choose Spell" opens a menu of spells in place of the tab, as the game
# did: the modern combat spells (1829), the Slayer's staff's (12050: Magic
# Dart, Crumble Undead and the waves), or, on the Ancient spellbook and only
# with the Ancient staff, Ancient Magicks (1689). Choosing one needs its
# levels (runes are checked as it is cast); "cancel" goes back.
#
# The spell is forgotten when the weapon changes (tabs.rb) or the spellbook
# does, and at logout. Casting a spell from the spellbook at someone does
# not change it: the fight then goes on with it (combat.rb).

require 'java'
java_import 'org.apollo.game.event.impl.ConfigEvent'
java_import 'org.apollo.game.event.impl.SetInterfaceTextEvent'
java_import 'org.apollo.game.event.impl.SwitchTabInterfaceEvent'
java_import 'org.apollo.game.model.EquipmentConstants'

module Combat
  module Autocast
    # The staff tab, its spell name and buttons.
    STAFF_TAB = 328
    SPELL_TEXT = 352
    NONE_SET = '(none set)'
    ATTACK_WITH_BUTTON = 349
    CHOOSE_SPELL_BUTTON = 353

    # Config 108's values.
    NONE = 0
    CHOSEN = 2
    AUTOCASTING = 3

    NO_STANCE = -1

    ANCIENT_STAFF = 4675
    SLAYERS_STAFF = 4170

    # The menus, the spell buttons on each, and their cancel buttons.
    MENUS = {
      1829 => (1830..1845).to_a.freeze, # modern
      12050 => (12051..12056).to_a.freeze, # the Slayer's staff
      1689 => [6162, 13114, 13125, 13136, 13147, 13158, 13167, 13178, 13189, 13202, 13215, 13228, 13241, 13254,
               13267, 13280].freeze, # Ancient Magicks
    }.freeze
    MODERN_MENU, SLAYERS_STAFF_MENU, ANCIENT_MENU = MENUS.keys
    MENU_OF_BUTTON = MENUS.flat_map { |menu, buttons| buttons.map { |button| [button, menu] } }.to_h.freeze
    CANCEL_BUTTONS = [2004, 12101, 6161].freeze

    NO_ANCIENT_STAFF = 'You can only autocast Ancient Magicks with an Ancient staff.'

    module_function

    # Whether a character's attacks cast its autocast spell.
    def active?(character)
      State.get(character, State::AUTOCAST_ON) == true
    end

    # The spell a character autocasts, or nil.
    def spell(character)
      active?(character) ? State.get(character, State::AUTOCAST_SPELL) : nil
    end

    # Whether a player holds a weapon with the staff tab.
    def staff?(player)
      Weapons.profile_for(player).weapon_class.interface == STAFF_TAB
    end

    # The menu of spells a player's book and staff can autocast, or why
    # there is none.
    def menu_for(player)
      weapon = player.equipment.get(EquipmentConstants::WEAPON)&.id
      if ::Magic::Spellbooks.book(player) == :ancient
        weapon == ANCIENT_STAFF ? ANCIENT_MENU : NO_ANCIENT_STAFF
      else
        weapon == SLAYERS_STAFF ? SLAYERS_STAFF_MENU : MODERN_MENU
      end
    end

    # "Choose Spell": opens the menu in place of the staff tab.
    def choose(player)
      return unless staff?(player)

      menu = menu_for(player)
      return player.send_message(menu) if menu.is_a?(String)

      player.send SwitchTabInterfaceEvent.new(COMBAT_TAB, menu)
    end

    # A spell on a menu was chosen: if the menu is the one the player's book
    # and staff open, and they have the levels, it is autocast from now on.
    def chosen(player, button)
      spell = ::Magic::Spells.for_autocast_button(button)
      return back(player) unless spell and staff?(player) and menu_for(player) == MENU_OF_BUTTON[button]

      refusal = ::Magic.level_refusal(player, spell)
      return player.send_message(refusal) if refusal

      State.set(player, State::AUTOCAST_SPELL, spell)
      player.send SetInterfaceTextEvent.new(SPELL_TEXT, spell.name)
      switch_on(player)
      back(player)
    end

    # The "Attack with" box: autocasting on or off, or the menu if no spell
    # has been chosen.
    def toggle(player)
      return unless staff?(player)
      return choose(player) if State.get(player, State::AUTOCAST_SPELL).nil?

      active?(player) ? switch_off(player) : switch_on(player)
    end

    def switch_on(player)
      State.set(player, State::AUTOCAST_ON, true)
      player.send ConfigEvent.new(Configs::AUTOCAST, AUTOCASTING)
      player.send ConfigEvent.new(Configs::ATTACK_STYLE, NO_STANCE)
    end

    # Back to fighting with the staff, the spell kept. The stance lights
    # again (the client lights one clicked by itself).
    def switch_off(player, light_stance = true)
      State.set(player, State::AUTOCAST_ON, false)
      player.send ConfigEvent.new(Configs::AUTOCAST, CHOSEN)
      player.send ConfigEvent.new(Configs::ATTACK_STYLE, Weapons.stance_index(player)) if light_stance
    end

    # A stance on the staff tab was clicked.
    def stance_chosen(player)
      switch_off(player, false) if active?(player)
    end

    # Forgets the spell (a new weapon, the other spellbook). Costs nothing
    # when there is none.
    def reset(player)
      return if State.get(player, State::AUTOCAST_SPELL).nil?

      was_active = active?(player)
      player.remove_attribute(State::AUTOCAST_SPELL)
      player.remove_attribute(State::AUTOCAST_ON)
      player.send ConfigEvent.new(Configs::AUTOCAST, NONE)
      player.send SetInterfaceTextEvent.new(SPELL_TEXT, NONE_SET)
      player.send ConfigEvent.new(Configs::ATTACK_STYLE, Weapons.stance_index(player)) if was_active
    end

    # Back from a menu to the weapon's tab.
    def back(player)
      player.send SwitchTabInterfaceEvent.new(COMBAT_TAB, Weapons.profile_for(player).weapon_class.interface)
    end
  end
end

on :login do |player|
  # a client logging in again may still show a spell from before
  player.send ConfigEvent.new(Combat::Configs::AUTOCAST, Combat::Autocast::NONE)
  player.send SetInterfaceTextEvent.new(Combat::Autocast::SPELL_TEXT, Combat::Autocast::NONE_SET)
end

on :event, :button do |ctx, player, event|
  id = event.interface_id
  autocast = Combat::Autocast
  if id == autocast::CHOOSE_SPELL_BUTTON
    autocast.choose(player)
  elsif id == autocast::ATTACK_WITH_BUTTON
    autocast.toggle(player)
  elsif autocast::MENU_OF_BUTTON.key?(id)
    autocast.chosen(player, id)
  elsif autocast::CANCEL_BUTTONS.include?(id)
    autocast.back(player)
  elsif (style = Combat::Weapons.button(id)) and style[0].interface == autocast::STAFF_TAB
    autocast.stance_chosen(player)
  end
end
