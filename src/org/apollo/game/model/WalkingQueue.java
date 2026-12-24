package org.apollo.game.model;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Queue;
import java.util.function.Predicate;

/**
 * A queue of {@link Direction}s which a {@link Character} will follow.
 * @author Graham
 */
public final class WalkingQueue {

	/**
	 * The maximum size of the queue. If any additional steps are added, they
	 * are discarded.
	 */
	private static final int MAXIMUM_SIZE = 128;

	/**
	 * Represents a single point in the queue.
	 * @author Graham
	 */
	private static final class Point {

		/**
		 * The point's position.
		 */
		private final Position position;

		/**
		 * The direction to walk to this point.
		 */
		private final Direction direction;

		/**
		 * Creates a point.
		 * @param position The position.
		 * @param direction The direction.
		 */
		public Point(Position position, Direction direction) {
			this.position = position;
			this.direction = direction;
		}

		@Override
		public String toString() {
			return Point.class.getName() + " [direction=" + direction + ", position=" + position + "]";
		}

	}

	/**
	 * The character whose walking queue this is.
	 */
	private Character character;

	/**
	 * The queue of directions.
	 */
	private Deque<Point> points = new ArrayDeque<Point>();

	/**
	 * The old queue of directions.
	 */
	private Deque<Point> oldPoints = new ArrayDeque<Point>();

	/**
	 * Flag indicating if this queue (only) should be ran: the path was
	 * ctrl-clicked. The character decides whether it can.
	 */
	private boolean runningQueue;

	/**
	 * Whether the path being added hit a step the collision map does not
	 * allow: the rest of the path is dropped.
	 */
	private boolean blocked;

	/**
	 * Creates a walking queue for the specified character.
	 * @param character The character.
	 */
	public WalkingQueue(Character character) {
		this.character = character;
	}

	/**
	 * Called every pulse, updates the queue.
	 */
	public void pulse() {
		if (character.isMovementHeld()) {
			clear(); // a held character's path is dropped, not walked when the hold ends
			character.setDirections(Direction.NONE, Direction.NONE);
			character.moved(false);
			return;
		}

		Position position = character.getPosition();

		Direction first = Direction.NONE;
		Direction second = Direction.NONE;

		Point next = points.poll();
		if (next != null) {
			first = next.direction;
			position = next.position;

			if (!points.isEmpty() && character.mayRun(runningQueue)) {
				next = points.poll();
				second = next.direction;
				position = next.position;
			}
		}

		character.setDirections(first, second);
		character.setPosition(position);
		character.moved(second != Direction.NONE);
	}

	/**
	 * Gets where the character will be after this tick's movement: one step
	 * along the queue, or two if it may run, exactly as {@link #pulse()} will
	 * move it unless the queue changes first. Movement comes after scheduled
	 * tasks in a tick, so this lets a task act on where the character is
	 * about to be (combat attacks on the tick the attacker arrives). A
	 * character held still (see {@link Character#holdMovement(long, long)})
	 * stays where it is.
	 * @return The position.
	 */
	public Position getNextPosition() {
		Point first = points.peekFirst();
		if (first == null || character.isMovementHeld()) {
			return character.getPosition();
		}
		if (points.size() > 1 && character.mayRun(runningQueue)) {
			Iterator<Point> it = points.iterator();
			it.next();
			return it.next().position;
		}
		return first.position;
	}

	/**
	 * Sets the running queue flag.
	 * @param running The running queue flag.
	 */
	public void setRunningQueue(boolean running) {
		this.runningQueue = running;
	}

	/**
	 * Adds the first step to the queue, attempting to connect the server and
	 * client position by looking at the previous queue.
	 * @param clientConnectionPosition The first step.
	 * @return {@code true} if the queues could be connected correctly,
	 * {@code false} if not.
	 */
	public boolean addFirstStep(Position clientConnectionPosition) {
		Position serverPosition = character.getPosition();

		int deltaX = clientConnectionPosition.getX() - serverPosition.getX();
		int deltaY = clientConnectionPosition.getY() - serverPosition.getY();

		if (Direction.isConnectable(deltaX, deltaY)) {
			points.clear();
			oldPoints.clear();
			blocked = false;

			addStep(clientConnectionPosition);
			return true;
		}

		Queue<Position> travelBackQueue = new ArrayDeque<Position>();

		Point oldPoint;
		while ((oldPoint = oldPoints.pollLast()) != null) {
			Position oldPosition = oldPoint.position;

			deltaX = oldPosition.getX() - serverPosition.getX();
			deltaY = oldPosition.getY() - serverPosition.getY();

			travelBackQueue.add(oldPosition);

			if (Direction.isConnectable(deltaX, deltaY)) {
				points.clear();
				oldPoints.clear();
				blocked = false;

				for (Position travelBackPosition : travelBackQueue) {
					addStep(travelBackPosition);
				}

				addStep(clientConnectionPosition);
				return true;
			}
		}

		oldPoints.clear();
		return false;
	}

	/**
	 * Adds a step to the queue, walking in a straight (or diagonal) line to
	 * it from the last step. Each step is checked against the collision map:
	 * the first one that cannot be taken ends the path, and later steps are
	 * ignored until the queue is cleared or a new path starts.
	 * @param step The step to add.
	 */
	public void addStep(Position step) {
		Point last = getLast();

		int x = step.getX();
		int y = step.getY();

		int deltaX = x - last.position.getX();
		int deltaY = y - last.position.getY();

		int max = Math.max(Math.abs(deltaX), Math.abs(deltaY));

		for (int i = 0; i < max; i++) {
			if (deltaX < 0) {
				deltaX++;
			} else if (deltaX > 0) {
				deltaX--;
			}

			if (deltaY < 0) {
				deltaY++;
			} else if (deltaY > 0) {
				deltaY--;
			}

			addStep(x - deltaX, y - deltaY);
		}
	}

	/**
	 * Adds a step.
	 * @param x The x coordinate of this step.
	 * @param y The y coordinate of this step.
	 */
	private void addStep(int x, int y) {
		if (points.size() >= MAXIMUM_SIZE || blocked) {
			return;
		}

		Point last = getLast();

		int deltaX = x - last.position.getX();
		int deltaY = y - last.position.getY();

		Direction direction = Direction.fromDeltas(deltaX, deltaY);

		if (direction != Direction.NONE) {
			// a step the client's own pathfinder would never take (a forged or
			// out of date path) ends the path there
			if (!World.getWorld().getCollisionMap().traversable(last.position, direction)) {
				blocked = true;
				return;
			}
			Point p = new Point(new Position(x, y, last.position.getHeight()), direction);
			points.add(p);
			oldPoints.add(p);
		}
	}

	/**
	 * Gets the last point.
	 * @return The last point.
	 */
	private Point getLast() {
		Point last = points.peekLast();
		if (last == null) {
			return new Point(character.getPosition(), Direction.NONE);
		}
		return last;
	}

	/**
	 * Clears the walking queue.
	 */
	public void clear() {
		points.clear();
		oldPoints.clear();
		blocked = false;
	}

	/**
	 * Drops every step after those the next pulse takes, so the character
	 * stops where {@link #getNextPosition()} says: a spell cast on the tick
	 * its caster arrives in reach ends the walk there.
	 */
	public void stopAfterNextMove() {
		int keep = points.size() > 1 && character.mayRun(runningQueue) ? 2 : 1;
		while (points.size() > keep) {
			points.removeLast();
		}
	}

	/**
	 * Ends the path before the first of its tiles that matches, so the
	 * character stops short of it.
	 * @param tile The tiles to stop short of.
	 * @return The steps taken off the path, from that tile on; none if no tile
	 * matches.
	 */
	public List<Position> cutBefore(Predicate<Position> tile) {
		int keep = 0;
		for (Point point : points) {
			if (tile.test(point.position)) {
				break;
			}
			keep++;
		}

		Deque<Position> cut = new ArrayDeque<>();
		while (points.size() > keep) {
			cut.addFirst(points.removeLast().position);
			oldPoints.removeLast(); // it ends with the same steps
		}
		return List.copyOf(cut);
	}

	/**
	 * Gets the size of the queue.
	 * @return The size of the queue.
	 */
	public int size() {
		return points.size();
	}

}
