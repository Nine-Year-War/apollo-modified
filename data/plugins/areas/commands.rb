# ::area, for admins building content: where the player stands, and the areas
# there with what they say.

on :command, :area, RIGHTS_ADMIN do |player, _command|
  position = player.position
  areas = World.world.area_map.at(position)
  player.send_message "#{position.x}, #{position.y}, plane #{position.height}: Wilderness level " \
                      "#{Wilderness.level(position)}, #{Areas.multi?(position) ? 'multi' : 'single'}-way combat."
  areas.each { |area| player.send_message "#{area.name}: #{area.properties.map { |name, value| "#{name} #{value}" }.join(', ')}" }
  player.send_message 'There are no areas here.' if areas.empty?
end
