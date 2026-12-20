# ::interface [id] opens an interface by id. Open to every player for now.

on :command, :interface, RIGHTS_STANDARD do |player, command|
  id = command.arguments.first
  if command.arguments.length == 1 and id.match?(/\A\d+\z/)
    player.interface_set.open_window(id.to_i)
  else
    player.send_message 'Syntax: ::interface [id]'
  end
end
