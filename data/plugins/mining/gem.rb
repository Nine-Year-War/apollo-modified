GEMS = {}

# Named MiningGem rather than Gem: Gem is RubyGems' top-level module in modern
# Ruby, and reopening it as a class raises a TypeError.
class MiningGem
  attr_reader :id, :chance

  def initialize(id, chance)
    @id = id
    @chance = chance
  end
end

def append_gem(gem)
  GEMS[gem.id] = gem
end

append_gem(MiningGem.new(1623, 0)) # uncut sapphire
append_gem(MiningGem.new(1605, 0)) # uncut emerald
append_gem(MiningGem.new(1619, 0)) # uncut ruby
append_gem(MiningGem.new(1617, 0)) # uncut diamond
