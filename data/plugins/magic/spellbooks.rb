# Spellbooks: the modern spellbook, which every player starts with, and
# Ancient Magicks, which praying at the Ancient altar switches to and back
# (altar.rb). A player casts only from the book they have open.
#
# The book is saved with the player. The engine opens the modern book on the
# magic tab at login; a player with the Ancient one gets theirs straight
# after.

require 'java'
java_import 'org.apollo.game.event.impl.SwitchTabInterfaceEvent'
java_import 'org.apollo.game.model.SavedAttributes'

module Magic
  module Spellbooks
    # The magic tab, and each book's interface on it.
    MAGIC_TAB = 6
    INTERFACES = { modern: 1151, ancient: 12855 }.freeze

    # The player attribute holding the book, saved as its name; none means
    # the modern one.
    BOOK = 'magic.spellbook'
    SavedAttributes.register(BOOK)

    module_function

    # The book a player has open: :modern or :ancient.
    def book(player)
      player.get_attribute(BOOK) == 'ancient' ? :ancient : :modern
    end

    # Opens a book on a player's magic tab.
    def switch(player, book)
      raise ArgumentError, "no spellbook #{book}" unless INTERFACES.key?(book)

      book == :modern ? player.remove_attribute(BOOK) : player.set_attribute(BOOK, book.to_s)
      show(player)
      # a spell chosen to autocast was from the other book
      Combat::Autocast.reset(player) if defined?(Combat::Autocast)
    end

    def show(player)
      player.send SwitchTabInterfaceEvent.new(MAGIC_TAB, INTERFACES.fetch(book(player)))
    end
  end
end

on :login do |player|
  Magic::Spellbooks.show(player) unless Magic::Spellbooks.book(player) == :modern
end
