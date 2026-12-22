# Magic commands, for admins testing content: ::spellbook opens a book
# without a trip to the Ancient altar.

on :command, :spellbook, RIGHTS_ADMIN do |player, command|
  book = command.arguments.first&.downcase&.to_sym
  if Magic::Spellbooks::INTERFACES.key?(book)
    Magic::Spellbooks.switch(player, book)
    player.send_message "Your spellbook is now the #{book} one."
  else
    player.send_message "You use the #{Magic::Spellbooks.book(player)} spellbook. " \
                        "Use ::spellbook [#{Magic::Spellbooks::INTERFACES.keys.join('|')}] to change."
  end
end
