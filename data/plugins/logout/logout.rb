LOGOUT_BUTTON_ID = 2458

on :button, LOGOUT_BUTTON_ID do |player|
  # the combat plugin is optional: only consult it if it is installed
  if defined?(Combat) && Combat.logout_locked?(player)
    player.send_message "You can't log out until 10 seconds after the end of combat."
  else
    player.logout
  end
end
