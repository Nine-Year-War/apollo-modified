# Combat commands: style and retaliation for players, testing aids for admins.

require 'java'
java_import 'org.apollo.game.model.Skill'

on :command, :style do |player, command|
  style = command.arguments.first&.downcase
  if style.nil?
    player.send_message "Your attack style is #{Combat.style(player)}. " \
                        "Use ::style [#{Combat::Formulas::STYLES.join('|')}] to change it."
  elsif Combat::Formulas::STYLES.include?(style)
    player.set_attribute(Combat::State::STYLE, style)
    player.send_message "Your attack style is now #{style}."
  else
    player.send_message "Unknown style. Choose one of: #{Combat::Formulas::STYLES.join(', ')}."
  end
end

on :command, :retaliate do |player, command|
  enabled = !Combat.auto_retaliate?(player)
  player.set_attribute(Combat::State::AUTO_RETALIATE, enabled)
  player.send_message "Auto retaliate is now #{enabled ? 'on' : 'off'}."
end

# Shows the numbers behind your attacks, for tuning content.
on :command, :combat do |player, command|
  weapon = Combat::Equipment.weapon_for(player)
  style_bonuses = Combat::Formulas::STYLE_BONUSES.fetch(Combat.style(player))
  skills = player.skill_set
  max_hit = Combat::Formulas.max_hit(skills.get_skill(Skill::STRENGTH).current_level, style_bonuses[1],
                                     weapon.strength_bonus)
  player.send_message "#{weapon.name}: speed #{weapon.speed}, attack +#{weapon.attack_bonus}, " \
                      "strength +#{weapon.strength_bonus}, max hit #{max_hit}."
  player.send_message "Armour defence +#{Combat::Equipment.defence_bonus_for(player)}, " \
                      "style #{Combat.style(player)}."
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
