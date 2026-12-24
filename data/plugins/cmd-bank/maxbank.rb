# ::maxbank fills a player's bank with every item in data/maxbank.txt: one item
# per line, its id and its name separated by a tab. The name is for whoever
# reads the list; the id is what counts. The list is read when the server
# starts.
module MaxBank
  LIST = 'data/maxbank.txt'
  AMOUNT = 1_000_000

  module_function

  # The ids in a list, in its order. Empty lines and lines starting with # are
  # skipped.
  def load(path)
    ids = []
    File.foreach(path).with_index(1) do |line, number|
      next if line.strip.empty? or line.start_with?('#')

      id = line[/\A(\d+)\t/, 1]
      raise "#{path}:#{number}: expected an item id, a tab and a name" unless id

      ids << id.to_i
    end
    ids.uniq.freeze
  end

  # Raises each item in a player's bank to AMOUNT. One they have more of stays
  # as it is, so nothing is taken away and doing it again changes nothing. The
  # client hears of it once, not once an item.
  # Returns how many of the items there was no room for.
  def fill(player, ids)
    bank = player.bank
    left_out = 0
    bank.transact do
      ids.each do |id|
        missing = AMOUNT - bank.get_amount(id)
        left_out += 1 if missing > 0 and bank.add(id, missing) > 0
      end
      true
    end
    left_out
  end

  ITEMS = load(LIST)
end

on :command, :maxbank, RIGHTS_STANDARD do |player, command|
  total = MaxBank::ITEMS.size
  left_out = MaxBank.fill(player, MaxBank::ITEMS)
  if left_out == 0
    player.send_message "Your bank now has 1,000,000 of each of #{total} items."
  else
    player.send_message "Not enough bank space: #{left_out} of the #{total} items did not fit."
  end
end
