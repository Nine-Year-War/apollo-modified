# Chasing a target: how a fighter out of reach moves towards it, for every
# combat style.
#
# As in the game, there are two kinds of movement:
#
# - Clicking Attack (or retaliating) walks the path the client itself walks
#   to a player: the shortest way round anything in between, to a side of
#   the target's tile (PathFinder#find_object). If there is none, the
#   attacker says so and the fight ends.
# - Once the target moves, the attacker follows it a step at a time,
#   straight towards it: diagonally if it can, otherwise along x, otherwise
#   along y. Following does not look for a way round, so a tree, a rock or
#   the corner of a wall between them stops the attacker until the target
#   comes back into the open, or the player clicks Attack again (which
#   searches afresh). This is the game's own behaviour, which players use
#   to escape and to make others stand still.
#
# Each style stops the chase as soon as it can attack (see CombatAction).
# Both kinds cost little: one search per click, then a step or two a tick. A
# search that finds no way is the dearest (it explores everything in reach,
# about 0.1 ms), so it is remembered: clicking the same unmoved target again
# from the same tile within FAILED_SEARCH_TICKS fails without searching, and a
# client sending Attack every tick costs one search, not one a tick.

require 'java'
java_import 'org.apollo.game.model.Direction'
java_import 'org.apollo.game.model.Position'

module Combat
  module Chase
    # The directions tried, in order, to step off a target's tile, and the
    # step each takes.
    STEP_OFF = { Direction::WEST => [-1, 0], Direction::EAST => [1, 0], Direction::SOUTH => [0, -1],
                 Direction::NORTH => [0, 1] }.freeze

    # Steps queued at a time when following: a runner takes both this tick,
    # a walker the second next tick (unless the target has moved, which
    # replaces them).
    FOLLOW_STEPS = 2

    # How long a search that found no way is trusted (see the top).
    FAILED_SEARCH_TICKS = 3

    CANT_REACH = "I can't reach that!"

    module_function

    # Moves an attacker towards a target for this tick: along the clicked
    # path to where the target was, or, once it has moved, a step or two
    # after it. Returns false if the target cannot be reached at all (the
    # fight should end).
    def towards(attacker, target_position)
      return true if attacker.movement_held? # frozen or stunned: the fight waits

      chase = State.get(attacker, State::CHASE)
      return true if chase == target_position and attacker.walking_queue.size.positive?

      State.set(attacker, State::CHASE, target_position)
      here = attacker.position
      attacker.walking_queue.clear
      if here == target_position
        step_off(attacker)
      elsif chase.nil?
        return walk_path(attacker, here, target_position)
      else
        follow(attacker, here, target_position)
      end
      true
    end

    # Walks the client's path to a side of the target's tile.
    def walk_path(attacker, here, target_position)
      path = search(attacker, here, target_position)
      if path.nil?
        attacker.send_message CANT_REACH
        return false
      end
      queue = attacker.walking_queue
      path.each { |waypoint| queue.add_step waypoint }
      true
    end

    # Whether a search from a tile to a target's tile found no way a moment
    # ago.
    def failed_recently?(attacker, here, target_position)
      failed = State.get(attacker, State::CHASE_FAILED)
      failed and failed[0] == target_position and failed[1] == here and
        Combat.tick - failed[2] < FAILED_SEARCH_TICKS
    end

    # Searches for the client's path, remembering a search that finds none.
    def search(attacker, here, target_position)
      return nil if failed_recently?(attacker, here, target_position)

      path = World.world.path_finder.find_object(here, target_position.x, target_position.y, 1, 1, 0)
      State.set(attacker, State::CHASE_FAILED, [target_position, here, Combat.tick].freeze) if path.nil?
      path
    end

    # Queues up to FOLLOW_STEPS steps straight towards the target, stopping
    # where the way is blocked.
    def follow(attacker, here, target_position)
      queue = attacker.walking_queue
      FOLLOW_STEPS.times do
        here = follow_step(here, target_position)
        break if here.nil?

        queue.add_step here
      end
    end

    # The tile one step from a tile towards a target, or nil if blocked: the
    # diagonal step if the target is off both axes and the step is open,
    # otherwise the step along x, otherwise along y. Never onto the target.
    def follow_step(from, to)
      dx = to.x <=> from.x
      dy = to.y <=> from.y
      collision = World.world.collision_map
      step_x, step_y = [[dx, dy], [dx, 0], [0, dy]].find do |x, y|
        next false if (x.zero? and y.zero?) or (from.x + x == to.x and from.y + y == to.y)

        collision.traversable(from, Direction.from_deltas(x, y))
      end
      step_x && Position.new(from.x + step_x, from.y + step_y, from.height)
    end

    # Steps off the target's tile, to the first open side.
    def step_off(attacker)
      here = attacker.position
      direction, (dx, dy) = STEP_OFF.find { |candidate, _| World.world.collision_map.traversable(here, candidate) }
      return if direction.nil?

      attacker.walking_queue.add_step Position.new(here.x + dx, here.y + dy, here.height)
    end
  end
end
