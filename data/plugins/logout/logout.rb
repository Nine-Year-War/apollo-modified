LOGOUT_BUTTON_ID = 2458

on :button, LOGOUT_BUTTON_ID do |player|
  if World.world.may_log_out(player)
    player.logout
  else
    player.send_message "You can't log out until 10 seconds after the end of combat."
  end
end
