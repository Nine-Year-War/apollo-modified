# Combat settings: rules, timings, client ids and experience rates. All of it
# is content, so tune freely. Timings are in game ticks of 600 ms.

require 'java'
java_import 'org.apollo.game.model.Position'

module Combat
  # A rectangular area of the map, inclusive of its bounds.
  Area = Data.define(:min_x, :min_y, :max_x, :max_y) do
    def contains?(position)
      position.x.between?(min_x, max_x) and position.y.between?(min_y, max_y)
    end
  end

  WILDERNESS = Area.new(min_x: 2944, min_y: 3520, max_x: 3391, max_y: 3967)

  # Where players reappear after dying (Lumbridge).
  RESPAWN_POSITION = Position.new(3222, 3218, 0)

  # The right-click option slot used for "Attack". Slot 1 is the one the 317
  # client sends as opcode 128.
  ATTACK_OPTION = 1

  DEATH_ANIMATION = 836

  # Ticks from the killing blow to the respawn: the death animation starts on
  # the first and the player respawns on the last.
  DEATH_TICKS = 5

  # How long a player stays "in combat" with their last opponent after a hit.
  # Whilst it lasts, nobody else can attack either of them (single-way combat).
  SINGLE_COMBAT_TICKS = 8

  # How long after their last hit, given or taken, a player cannot log out.
  LOGOUT_LOCK_TICKS = 16

  # How far a target can get away before the attacker gives up chasing.
  MAX_CHASE_DISTANCE = 15

  # Experience per point of damage: to the skill(s) the attack style trains
  # (split evenly when it trains several), and to Hitpoints.
  EXPERIENCE_PER_DAMAGE = 4.0
  HITPOINTS_EXPERIENCE_PER_DAMAGE = 4.0 / 3

  # Prototype default: players can fight anywhere, so combat can be tried in
  # Lumbridge. Admins toggle it with ::pvp; when off, only the Wilderness
  # allows combat, with the usual level-range rule (see rules.rb).
  @pvp_everywhere = true

  class << self
    attr_accessor :pvp_everywhere
  end
end
