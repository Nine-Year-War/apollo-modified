require 'java'
java_import 'org.apollo.game.action.DistancedAction'
java_import 'org.apollo.game.model.inter.bank.BankUtils'

# What the objects in a bank open, by their id and the number of the option
# clicked: a booth's "Use-quickly", and a deposit box's "Deposit".
BANK_OBJECTS = {
  [2213, 2] => :open_bank,
  [9398, 1] => :open_deposit_box
}.freeze
BANK_OBJECT_SIZE = 1

# Walks to an object in a bank, and opens what it opens.
class BankAction < DistancedAction
  attr_reader :position, :opens

  def initialize(character, position, opens)
    super 0, true, character, position, BANK_OBJECT_SIZE
    @position = position
    @opens = opens
  end

  def executeAction
    character.turn_to @position
    BankUtils.send @opens, character
    stop
  end

  def equals(other)
    return (get_class == other.get_class and @position == other.position and @opens == other.opens)
  end
end

on :event, :object_action do |ctx, player, event|
  opens = BANK_OBJECTS[[event.id, event.option]]
  player.startAction BankAction.new(player, event.position, opens) if opens
end

# TODO: when we have NPCs/dialogue, also respond to clicking on them
