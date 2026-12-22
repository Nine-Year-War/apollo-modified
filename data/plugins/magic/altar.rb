# The Ancient altar in the Jaldraocht Pyramid ("A mysterious ancient altar to
# some forgotten god..."): praying at it opens Ancient Magicks, and praying
# again the modern spellbook. The prayer plugin walks the player to it, as
# to any altar, and calls this instead of refilling Prayer points. There are
# no quests yet, so Desert Treasure is not needed.

require 'java'
java_import 'org.apollo.game.model.Animation'

module Magic
  module Altar
    ANCIENT_ALTAR = 6552

    module_function

    def pray(player)
      player.play_animation Animation.new(Prayer::Altars::PRAY_ANIMATION)
      if Spellbooks.book(player) == :ancient
        Spellbooks.switch(player, :modern)
        player.send_message 'You feel a strange drain upon your memory...'
      else
        Spellbooks.switch(player, :ancient)
        player.send_message 'You feel a strange wisdom fill your mind...'
      end
    end
  end
end

Prayer::Altars.use(Magic::Altar::ANCIENT_ALTAR) { |player, _altar| Magic::Altar.pray(player) }
