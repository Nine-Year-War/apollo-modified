# "Attack" on the right-click menu: there only where players may be fought, as
# areas.rb does the crossed swords. It is sent when it changes: at the end of
# the tick in which a player crosses the edge of an area.
#
# It is only what the client shows. Whether an attack is allowed is asked when
# it is made (rules.rb).

require 'java'
java_import 'org.apollo.game.event.impl.SetPlayerActionEvent'

module Combat
  module AttackOption
    # The player attribute holding whether the client has the option.
    SHOWN = 'combat.attack_option_shown'

    module_function

    def update(player)
      shown = Rules.fighting_ground?(player.position)
      return if shown == player.get_attribute(SHOWN)

      player.set_attribute(SHOWN, shown)
      player.send SetPlayerActionEvent.new(ATTACK_OPTION, shown ? 'Attack' : nil, true)
    end
  end

  World.world.area_map.add_listener { |player, _left, _entered| AttackOption.update(player) }
end

on :login do |player|
  Combat::AttackOption.update(player)
end
