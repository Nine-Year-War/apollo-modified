# The combat interfaces: the combat tab (weapon, attack style buttons and
# special attack bar), auto retaliate on the player controls tab, and the
# bonuses on the equipment tab. The same listener makes players stand, walk
# and run the way their weapon is held.
#
# They are refreshed when a player logs in and whenever the item in an
# equipment slot changes, through an inventory listener on the equipment. A
# change of amount only (an arrow fired, a dart thrown) leaves the tab as it
# is and costs a comparison. Buttons arrive as
# ButtonEvents. The client has already updated its own config for style and auto
# retaliate buttons. The server records the choice and sends it back: what a
# client was last sent is what it is put back to when a click is lost.

require 'java'
require 'set'
java_import 'org.apollo.game.event.impl.ConfigEvent'
java_import 'org.apollo.game.event.impl.SetInterfaceHiddenEvent'
java_import 'org.apollo.game.event.impl.SetInterfaceItemModelEvent'
java_import 'org.apollo.game.event.impl.SetInterfaceTextEvent'
java_import 'org.apollo.game.event.impl.SwitchTabInterfaceEvent'
java_import 'org.apollo.game.model.EquipmentConstants'
java_import 'org.apollo.game.model.inv.InventoryAdapter'

module Combat
  module Tabs
    # Refreshes the combat interfaces when a player's equipment changes.
    class EquipmentListener < InventoryAdapter
      def initialize(player)
        super()
        @player = player
      end

      # A weapon slot change that keeps the same weapon (a dart thrown, a
      # stack added to) leaves the tab alone. A new weapon forgets the
      # autocast spell.
      def itemUpdated(inventory, slot, item)
        if slot == EquipmentConstants::WEAPON and Tabs.weapon_changed?(@player, item)
          Specials.set_active(@player, false) if Specials.active?(@player)
          Autocast.reset(@player)
          Tabs.refresh_combat_tab(@player)
          Weapons.apply_movement(@player)
        end
        Tabs.refresh_bonuses(@player)
      end

      def itemsUpdated(inventory)
        Autocast.reset(@player) if Tabs.weapon_changed?(@player, inventory.get(EquipmentConstants::WEAPON))
        Tabs.refresh_combat_tab(@player)
        Tabs.refresh_bonuses(@player)
        Weapons.apply_movement(@player)
      end
    end

    module_function

    def refresh_all(player)
      refresh_combat_tab(player)
      refresh_bonuses(player)
      Weapons.apply_movement(player)
      show_auto_retaliate(player)
    end

    # Shows the tab for the player's weapon: its name and model, the chosen
    # stance, and the special attack bar if the weapon has a special.
    # The player attribute holding the id of the weapon the tab shows.
    SHOWN_WEAPON = 'combat.shown_weapon'

    # Whether the item now in the weapon slot is a different weapon from the
    # one the combat tab shows.
    def weapon_changed?(player, item)
      player.get_attribute(SHOWN_WEAPON) != item&.id
    end

    def refresh_combat_tab(player)
      profile = Weapons.profile_for(player)
      player.set_attribute(SHOWN_WEAPON, profile.item_id)
      weapon_class = profile.weapon_class

      player.send SwitchTabInterfaceEvent.new(COMBAT_TAB, weapon_class.interface)
      player.send SetInterfaceTextEvent.new(weapon_class.name_text, profile.name)
      if weapon_class.model
        model = profile.item_id || SetInterfaceItemModelEvent::NO_ITEM
        player.send SetInterfaceItemModelEvent.new(weapon_class.model, model, WEAPON_MODEL_ZOOM)
      end
      show_style(player)

      if weapon_class.special_bar
        player.send SetInterfaceHiddenEvent.new(weapon_class.special_bar, Specials.of(player).nil?)
      end
      Specials.set_energy(player, Specials.energy(player))
      Specials.set_active(player, Specials.active?(player))
    end

    # The player attributes remembering the bonus texts last sent, in the
    # order of BONUS_TEXT, and the bonuses they came from.
    SENT_BONUS_TEXT = 'combat.bonus_text'
    SENT_BONUSES = 'combat.sent_bonuses'

    # Writes the player's equipment bonuses on the equipment tab: only the
    # lines that differ from what the client already shows. Bonuses that are
    # the very ones last written (the same items) cost nothing.
    def refresh_bonuses(player)
      bonuses = Equipment.bonuses_for(player)
      return if player.get_attribute(SENT_BONUSES).equal?(bonuses)

      player.set_attribute(SENT_BONUSES, bonuses)
      sent = player.get_attribute(SENT_BONUS_TEXT)
      texts = BONUS_TEXT.map do |bonus, (_component, label)|
        value = bonuses.public_send(bonus)
        "#{label}: #{value.negative? ? '-' : '+'}#{value.abs}"
      end
      return if texts == sent

      BONUS_TEXT.each_value.with_index do |(component, _label), index|
        player.send SetInterfaceTextEvent.new(component, texts[index]) unless sent and sent[index] == texts[index]
      end
      player.set_attribute(SENT_BONUS_TEXT, texts.freeze)
    end

    # A combat tab style button: records the stance if the button is on the
    # tab the player has. If it is not (a click from a tab that has since
    # changed), the client is put back right.
    def style_clicked(player, weapon_class, index)
      if Weapons.profile_for(player).weapon_class.interface == weapon_class.interface
        style_chosen(player, index)
      else
        show_style(player)
      end
    end

    # Fights in a stance from now on, and with the weapon itself if it was
    # autocasting.
    def style_chosen(player, index)
      Weapons.choose_stance(player, index)
      Autocast.active?(player) ? Autocast.switch_off(player) : show_style(player)
    end

    # Lights the stance the player fights in, or none if they autocast.
    def show_style(player)
      style = Autocast.active?(player) ? Autocast::NO_STANCE : Weapons.stance_index(player)
      player.send ConfigEvent.new(Configs::ATTACK_STYLE, style)
    end

    def auto_retaliate_chosen(player, enabled)
      State.set(player, State::AUTO_RETALIATE, enabled)
      show_auto_retaliate(player)
    end

    def show_auto_retaliate(player)
      player.send ConfigEvent.new(Configs::AUTO_RETALIATE, Combat.auto_retaliate?(player) ? 0 : 1)
    end

    SPECIAL_BUTTONS = Weapons::CLASSES.values.filter_map(&:special_button).to_set.freeze
  end
end

on :login do |player|
  player.equipment.add_listener Combat::Tabs::EquipmentListener.new(player)
  Combat::Tabs.refresh_all(player)
end

on :event, :button do |ctx, player, event|
  id = event.interface_id
  if (style = Combat::Weapons.button(id))
    Combat::Tabs.style_clicked(player, *style)
  elsif Combat::Tabs::SPECIAL_BUTTONS.include?(id)
    Combat::Specials.clicked(player)
  elsif id == Combat::AUTO_RETALIATE_ON_BUTTON
    Combat::Tabs.auto_retaliate_chosen(player, true)
  elsif id == Combat::AUTO_RETALIATE_OFF_BUTTON
    Combat::Tabs.auto_retaliate_chosen(player, false)
  end
end
