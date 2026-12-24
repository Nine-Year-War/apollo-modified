# Combat commands: shortcuts for players, testing aids for admins. The combat
# tab and the player controls tab do the same as ::style and ::retaliate.

require 'java'
java_import 'org.apollo.game.event.impl.ConfigEvent'
java_import 'org.apollo.game.model.RunEnergy'

on :command, :style do |player, command|
  stances = Combat::Weapons.profile_for(player).weapon_class.stances
  name = command.arguments.first&.downcase
  index = name && stances.index { |stance| stance.name.downcase == name || stance.style_name == name }
  describe = ->(stance) { "#{stance.name} (#{stance.attack_type}, #{stance.style_name})" }

  if name.nil?
    player.send_message "You fight with #{describe.(Combat::Weapons.stance_for(player))}. " \
                        "Use ::style [#{stances.map { |stance| stance.name.downcase }.join('|')}] to change."
  elsif index
    Combat::Weapons.choose_stance(player, index)
    player.send ConfigEvent.new(Combat::Configs::ATTACK_STYLE, index)
    player.send_message "You now fight with #{describe.(stances[index])}."
  else
    player.send_message "Your weapon has no #{name} style. Choose one of: " \
                        "#{stances.map { |stance| stance.name.downcase }.join(', ')}."
  end
end

on :command, :retaliate do |player, command|
  enabled = !Combat.auto_retaliate?(player)
  Combat::Tabs.auto_retaliate_clicked(player, enabled)
  player.send ConfigEvent.new(Combat::Configs::AUTO_RETALIATE, enabled ? 0 : 1)
  player.send_message "Auto retaliate is now #{enabled ? 'on' : 'off'}."
end

# Shows the numbers behind your attacks, for tuning content.
on :command, :combat do |player, command|
  profile = Combat::Weapons.profile_for(player)
  stance = Combat::Weapons.stance_for(player)
  bonuses = Combat::Equipment.bonuses_for(player)
  type = stance.attack_type
  special = Combat::Specials.of(player)
  style = Combat.combat_style_for(player)
  max_hit = style ? style.max_hit(player) : 0
  if style == Combat::Magic
    spell = Combat::Magic.spell(player)
    player.send_message "Autocasting #{spell.name} with #{profile.name}: speed #{Combat::Magic::SPEED}, " \
                        "max hit #{max_hit}, range #{Combat::Magic::RANGE}."
    player.send_message "Bonuses: magic attack +#{bonuses.magic}, magic defence +#{bonuses.defence_magic}."
    next
  end
  player.send_message "#{profile.name} (#{profile.weapon_class.name}): speed #{Combat.attack_speed(player)}, " \
                      "#{stance.name} (#{type}, #{stance.style_name}), max hit #{max_hit}."
  if style == Combat::Ranged
    ammo = Combat::Ranged.ammo_type(player)
    player.send_message "Range #{Combat::Ranged.range(player)}, ammo #{ammo ? "#{ammo.name} (+#{ammo.strength})" : 'none'}, " \
                        "ranged attack +#{bonuses.ranged}."
  else
    player.send_message "Bonuses: attack +#{bonuses.attack(type)}, strength +#{bonuses.strength}, " \
                        "defence +#{bonuses.defence_stab}/#{bonuses.defence_slash}/#{bonuses.defence_crush} (stab/slash/crush)."
  end
  player.send_message "Special: #{special ? "#{special.name}, #{special.energy}%" : 'none'}; " \
                      "energy #{Combat::Specials.energy(player)}%."
end

on :command, :pvp, RIGHTS_ADMIN do |player, command|
  Combat.pvp_everywhere = !Combat.pvp_everywhere
  where = Combat.pvp_everywhere ? 'everywhere' : 'only in the Wilderness'
  World.world.player_repository.each do |other|
    Combat::AttackOption.update(other)
    other.send_message "Player combat is now allowed #{where}."
  end
end

on :command, :heal, RIGHTS_ADMIN do |player, command|
  Combat.restore_stats(player)
  Combat::Specials.set_energy(player, Combat::SPECIAL_ENERGY_MAX)
  player.run_energy.energy = RunEnergy::MAXIMUM
  player.send_message 'Your stats, special attack and run energy have been restored.'
end
