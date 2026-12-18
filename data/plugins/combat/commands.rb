# Combat commands: style and retaliation for players, testing aids for admins.

on :command, :style do |player, command|
  name = command.arguments.first&.downcase
  style = name && Combat::Styles.find(name)
  if name.nil?
    player.send_message "Your attack style is #{Combat::Styles.of(player).name}. " \
                        "Use ::style [#{Combat::Styles.names.join('|')}] to change it."
  elsif style
    Combat::Styles.choose(player, style)
    player.send_message "Your attack style is now #{style.name}."
  else
    player.send_message "Unknown style. Choose one of: #{Combat::Styles.names.join(', ')}."
  end
end

on :command, :retaliate do |player, command|
  enabled = !Combat.auto_retaliate?(player)
  Combat::State.set(player, Combat::State::AUTO_RETALIATE, enabled)
  player.send_message "Auto retaliate is now #{enabled ? 'on' : 'off'}."
end

# Shows the numbers behind your attacks, for tuning content.
on :command, :combat do |player, command|
  weapon = Combat::Equipment.weapon_for(player)
  bonuses = Combat::Equipment.bonuses_for(player)
  type = weapon.attack_type
  player.send_message "#{weapon.name}: #{type}, speed #{weapon.speed}, max hit #{Combat::Melee.max_hit(player)}, " \
                      "style #{Combat::Styles.of(player).name}."
  player.send_message "Bonuses: attack +#{bonuses.attack(type)}, strength +#{bonuses.strength}, " \
                      "defence +#{bonuses.defence_stab}/#{bonuses.defence_slash}/#{bonuses.defence_crush} (stab/slash/crush)."
end

on :command, :pvp, RIGHTS_ADMIN do |player, command|
  Combat.pvp_everywhere = !Combat.pvp_everywhere
  where = Combat.pvp_everywhere ? 'everywhere' : 'only in the Wilderness'
  World.world.player_repository.each { |other| other.send_message "Player combat is now allowed #{where}." }
end

on :command, :heal, RIGHTS_ADMIN do |player, command|
  Combat.restore_stats(player)
  player.send_message 'Your stats have been restored.'
end
