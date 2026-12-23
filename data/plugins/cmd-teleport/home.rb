# ::home, a teleport home that costs nothing. It looks, takes and is stopped as
# a spell is (see the magic plugin's teleports.rb), and by one thing more: a
# fight in the last ten seconds, so that getting out of one costs runes.

require 'java'
java_import 'org.apollo.game.GameConstants'

on :command, :home, RIGHTS_STANDARD do |player, command|
  if Combat.logout_locked?(player)
    player.send_message "You can't use ::home until 10 seconds after the end of combat."
  else
    Magic::Teleports.teleport(player, GameConstants::HOME)
  end
end
