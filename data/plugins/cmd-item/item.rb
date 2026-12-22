on :command, :item, RIGHTS_STANDARD do |player, command|
  args = command.arguments
  if (1..2).include? args.length
    id = args[0].to_i
    amount = args.length == 2 ? args[1].to_i : 1

    player.inventory.add id, amount
  else
    player.send_message "Syntax: ::item [id] [amount=1]"
  end
end

on :command, :destroy, RIGHTS_ADMIN do |player, command|
  args = command.arguments
  if (1..2).include? args.length
    id = args[0].to_i
    amount = args.length == 2 ? args[1].to_i : 1

    player.inventory.remove id, amount
  else
    player.send_message "Syntax: ::destroy [id] [amount=1]"
  end
end

on :command, :empty, RIGHTS_ADMIN do |player, command|
  player.inventory.clear
end

# How many items lie on the ground, and on the admin's tile: for watching
# drops appear, become public and disappear.
on :command, :grounditems, RIGHTS_ADMIN do |player, command|
  ground = World.world.ground_items
  here = ground.get_items(player.position)
  mine = here.count { |item| item.owner == player.encoded_name }
  player.send_message "#{ground.size} items on the ground; #{here.size} on your tile, #{mine} of them yours."
end
