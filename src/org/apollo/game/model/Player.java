package org.apollo.game.model;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;

import org.apollo.game.event.Event;
import org.apollo.game.event.impl.ConfigEvent;
import org.apollo.game.event.impl.IdAssignmentEvent;
import org.apollo.game.event.impl.LogoutEvent;
import org.apollo.game.event.impl.SwitchTabInterfaceEvent;
import org.apollo.game.event.impl.UpdateWeightEvent;
import org.apollo.game.model.area.Area;
import org.apollo.game.model.def.ItemWeights;
import org.apollo.game.model.inter.bank.BankConstants;
import org.apollo.game.model.inv.AppearanceInventoryListener;
import org.apollo.game.model.inv.FullInventoryListener;
import org.apollo.game.model.inv.InventoryAdapter;
import org.apollo.game.model.inv.InventoryListener;
import org.apollo.game.model.inv.SynchronizationInventoryListener;
import org.apollo.game.model.skill.LevelUpSkillListener;
import org.apollo.game.model.skill.SkillListener;
import org.apollo.game.model.skill.SynchronizationSkillListener;
import org.apollo.game.sync.block.SynchronizationBlock;
import org.apollo.net.session.GameSession;
import org.apollo.security.PasswordHash;
import org.apollo.security.PlayerCredentials;

/**
 * A {@link Player} is a {@link Character} that a user is controlling.
 * @author Graham
 */
public final class Player extends Character {

	/**
	 * The prayer icon value for no icon.
	 */
	public static final int NO_PRAYER_ICON = -1;

	/**
	 * The ground item plane of a player whose client has not been sent any
	 * ground items since it logged in.
	 */
	public static final int NO_GROUND_ITEM_PLANE = -1;

	/**
	 * An enumeration with the different privilege levels a player can have.
	 * @author Graham
	 */
	public enum PrivilegeLevel {

		/**
		 * A standard (rights 0) account.
		 */
		STANDARD(0),

		/**
		 * A player moderator (rights 1) account.
		 */
		MODERATOR(1),

		/**
		 * An administrator (rights 2) account.
		 */
		ADMINISTRATOR(2);

		/**
		 * Gets the privilege level for the specified numerical level.
		 * @param numericalLevel The numerical level.
		 * @return The privilege level.
		 * @throws IllegalArgumentException if the numerical level is invalid.
		 */
		public static PrivilegeLevel valueOf(int numericalLevel) {
			for (PrivilegeLevel level : values()) {
				if (level.numericalLevel == numericalLevel) {
					return level;
				}
			}
			throw new IllegalArgumentException("invalid numerical level");
		}

		/**
		 * The numerical level used in the protocol.
		 */
		private final int numericalLevel;

		/**
		 * Creates a privilege level.
		 * @param numericalLevel The numerical level.
		 */
		private PrivilegeLevel(int numericalLevel) {
			this.numericalLevel = numericalLevel;
		}

		/**
		 * Gets the numerical level.
		 * @return The numerical level used in the protocol.
		 */
		public int toInteger() {
			return numericalLevel;
		}

	}

	/**
	 * Events sent before the player is in the world with a session (whilst
	 * logging in), sent on once it is.
	 */
	private final Queue<Event> queuedEvents = new ArrayDeque<Event>();

	/**
	 * Whether the initial events have still to be sent to the client.
	 */
	private boolean initialEventsPending;

	/**
	 * The player's credentials.
	 */
	private PlayerCredentials credentials;

	/**
	 * The hash of the player's password.
	 */
	private PasswordHash passwordHash;

	/**
	 * The privilege level.
	 */
	private PrivilegeLevel privilegeLevel = PrivilegeLevel.STANDARD;

	/**
	 * The membership flag.
	 */
	private boolean members = false;

	/**
	 * A flag indicating if the player has designed their character.
	 */
	private boolean designedCharacter = false;

	/**
	 * The {@link GameSession} currently attached to this {@link Player}.
	 */
	private GameSession session;

	/**
	 * The centre of the last region the client has loaded.
	 */
	private Position lastKnownRegion;

	/**
	 * A flag indicating if the region changed in the last cycle.
	 */
	private boolean regionChanged = false;

	/**
	 * The plane whose ground items the client was last sent, or {@link
	 * #NO_GROUND_ITEM_PLANE} before any were (see GroundItems).
	 */
	private int groundItemPlane = NO_GROUND_ITEM_PLANE;

	/**
	 * The areas the player is in, and where they were when that was worked
	 * out (see AreaMap).
	 */
	private List<Area> areas = List.of();

	/**
	 * See {@link #areas}.
	 */
	private Position areaPosition;

	/**
	 * The player's appearance.
	 */
	private Appearance appearance = Appearance.DEFAULT_APPEARANCE;

	/**
	 * The animations the player stands, walks and runs with.
	 */
	private MovementAnimations movementAnimations = MovementAnimations.DEFAULT;

	/**
	 * The prayer icon over the player's head, or {@link #NO_PRAYER_ICON}.
	 */
	private int prayerIcon = NO_PRAYER_ICON;

	/**
	 * Whether a skull shows over the player's head.
	 */
	private boolean skulled = false;

	/**
	 * Whether the player is to be saved at the end of this pulse.
	 */
	private boolean saveRequested = false;

	/**
	 * The player's run energy and run button.
	 */
	private final RunEnergy runEnergy = new RunEnergy(this);

	/**
	 * The player's place in the processing order (see {@link PidOrder}), or
	 * -1 when not online.
	 */
	private int pid = -1;

	/**
	 * The weight the player carries and wears, in kilograms.
	 */
	private double weight;

	/**
	 * The weight last shown to the client, in whole kilograms, or
	 * {@link Integer#MIN_VALUE} before the first.
	 */
	private int shownWeight = Integer.MIN_VALUE;

	/**
	 * The current maximum viewing distance of this player.
	 */
	private int viewingDistance = 1;

	/**
	 * A flag which indicates there are players that couldn't be added.
	 */
	private boolean excessivePlayers = false;

	/**
	 * This player's interface set.
	 */
	private final InterfaceSet interfaceSet = new InterfaceSet(this);

	/**
	 * A flag indicating if the player is withdrawing items as notes.
	 */
	private boolean withdrawingNotes = false; // TODO find a better place!

	/**
	 * Creates the {@link Player}.
	 * @param credentials The player's credentials.
	 * @param position The initial position.
	 */
	public Player(PlayerCredentials credentials, Position position) {
		super(position);
		init();
		this.credentials = credentials;
	}

	/**
	 * Gets this player's interface set.
	 * @return The interface set for this player.
	 */
	public InterfaceSet getInterfaceSet() {
		return interfaceSet;
	}

	/**
	 * Checks if there are excessive players.
	 * @return {@code true} if so, {@code false} if not.
	 */
	public boolean isExcessivePlayersSet() {
		return excessivePlayers;
	}

	/**
	 * Sets the excessive players flag.
	 */
	public void flagExcessivePlayers() {
		excessivePlayers = true;
	}

	/**
	 * Resets the excessive players flag.
	 */
	public void resetExcessivePlayers() {
		excessivePlayers = false;
	}

	/**
	 * Resets this player's viewing distance.
	 */
	public void resetViewingDistance() {
		viewingDistance = 1;
	}

	/**
	 * Gets this player's viewing distance.
	 * @return The viewing distance.
	 */
	public int getViewingDistance() {
		return viewingDistance;
	}

	/**
	 * Increments this player's viewing distance if it is less than the maximum
	 * viewing distance.
	 */
	public void incrementViewingDistance() {
		if (viewingDistance < Position.MAX_DISTANCE) {
			viewingDistance++;
		}
	}

	/**
	 * Decrements this player's viewing distance if it is greater than 1.
	 */
	public void decrementViewingDistance() {
		if (viewingDistance > 1) { // TODO should it be 0?
			viewingDistance--;
		}
	}

	/**
	 * Checks if this player has ever known a region.
	 * @return {@code true} if so, {@code false} if not.
	 */
	public boolean hasLastKnownRegion() {
		return lastKnownRegion != null;
	}

	/**
	 * Gets the last known region.
	 * @return The last known region, or {@code null} if the player has never
	 * known a region.
	 */
	public Position getLastKnownRegion() {
		return lastKnownRegion;
	}

	/**
	 * Sets the last known region.
	 * @param lastKnownRegion The last known region.
	 */
	public void setLastKnownRegion(Position lastKnownRegion) {
		this.lastKnownRegion = lastKnownRegion;
	}

	/**
	 * Gets the privilege level.
	 * @return The privilege level.
	 */
	public PrivilegeLevel getPrivilegeLevel() {
		return privilegeLevel;
	}

	/**
	 * Sets the privilege level.
	 * @param privilegeLevel The privilege level.
	 */
	public void setPrivilegeLevel(PrivilegeLevel privilegeLevel) {
		this.privilegeLevel = privilegeLevel;
	}

	/**
	 * Checks if this player account has membership.
	 * @return {@code true} if so, {@code false} if not.
	 */
	public boolean isMembers() {
		return members;
	}

	/**
	 * Changes the membership status of this player.
	 * @param members The new membership flag.
	 */
	public void setMembers(boolean members) {
		this.members = members;
	}

	/**
	 * Sets the player's {@link GameSession}.
	 * @param session The player's {@link GameSession}.
	 * @param reconnecting The reconnecting flag.
	 */
	public void setSession(GameSession session, boolean reconnecting) {
		this.session = session;
		// sent by the world once the player is registered: the id assignment
		// needs the index registration gives the player
		this.initialEventsPending = !reconnecting;
		getBlockSet().add(SynchronizationBlock.createAppearanceBlock(this));
	}

	/**
	 * Sends the events which set up a newly logged in client, unless the
	 * player is reconnecting. Called by the {@link World} on the game thread,
	 * once the player is registered.
	 */
	void sendInitialEventsIfPending() {
		if (initialEventsPending) {
			initialEventsPending = false;
			sendInitialEvents();
		}
	}

	/**
	 * Gets the player's credentials.
	 * @return The player's credentials.
	 */
	public PlayerCredentials getCredentials() {
		return credentials;
	}

	/**
	 * Gets the hash of the player's password.
	 * @return The hash, or {@code null} if none has been set.
	 */
	public PasswordHash getPasswordHash() {
		return passwordHash;
	}

	/**
	 * Sets the hash of the player's password. A player cannot be saved without
	 * one.
	 * @param passwordHash The hash.
	 */
	public void setPasswordHash(PasswordHash passwordHash) {
		this.passwordHash = passwordHash;
	}

	@Override
	public void send(Event event) {
		if (isActive() && session != null) {
			if (!queuedEvents.isEmpty()) {
				for (Event queuedEvent : queuedEvents) {
					session.dispatchEvent(queuedEvent);
				}
				queuedEvents.clear();
			}
			session.dispatchEvent(event);
		} else {
			queuedEvents.add(event);
		}
	}

	/**
	 * Initialises this player.
	 */
	private void init() {
		initInventories();
		initSkills();
	}

	/**
	 * Initialises the player's skills.
	 */
	private void initSkills() {
		SkillSet skills = getSkillSet();

		// synchronization listener
		SkillListener syncListener = new SynchronizationSkillListener(this);

		// level up listener
		SkillListener levelUpListener = new LevelUpSkillListener(this);

		// add the listeners
		skills.addListener(syncListener);
		skills.addListener(levelUpListener);
	}

	/**
	 * Initialises the player's inventories.
	 */
	private void initInventories() {
		Inventory inventory = getInventory();
		Inventory bank = getBank();
		Inventory equipment = getEquipment();

		// TODO only add bank listener when it is open? (like Hyperion)

		// inventory full listeners
		InventoryListener fullInventoryListener = new FullInventoryListener(this, FullInventoryListener.FULL_INVENTORY_MESSAGE);
		InventoryListener fullBankListener = new FullInventoryListener(this, FullInventoryListener.FULL_BANK_MESSAGE);
		InventoryListener fullEquipmentListener = new FullInventoryListener(this, FullInventoryListener.FULL_EQUIPMENT_MESSAGE);

		// equipment appearance listener
		InventoryListener appearanceListener = new AppearanceInventoryListener(this);

		// synchronization listeners
		InventoryListener syncInventoryListener = new SynchronizationInventoryListener(this, SynchronizationInventoryListener.INVENTORY_ID);
		InventoryListener syncBankListener = new SynchronizationInventoryListener(this, BankConstants.BANK_INVENTORY_ID);
		InventoryListener syncEquipmentListener = new SynchronizationInventoryListener(this, SynchronizationInventoryListener.EQUIPMENT_ID);

		// add the listeners
		inventory.addListener(syncInventoryListener);
		inventory.addListener(fullInventoryListener);
		bank.addListener(syncBankListener);
		bank.addListener(fullBankListener);
		equipment.addListener(syncEquipmentListener);
		equipment.addListener(appearanceListener);
		equipment.addListener(fullEquipmentListener);

		// weight listener
		InventoryListener weightListener = new InventoryAdapter() {

			@Override
			public void itemUpdated(Inventory inventory, int slot, Item item) {
				updateWeight();
			}

			@Override
			public void itemsUpdated(Inventory inventory) {
				updateWeight();
			}

		};
		inventory.addListener(weightListener);
		equipment.addListener(weightListener);
	}

	/**
	 * Sends the initial events.
	 */
	private void sendInitialEvents() {
		// vital initial stuff
		send(new IdAssignmentEvent(getIndex(), members)); // TODO should this be sent when we reconnect?
		sendMessage("Welcome to RuneScape.");

		// character design screen
		if (!designedCharacter) {
			interfaceSet.openWindow(3559); // TODO make the interface id a constant or something?
		}

		// tabs TODO make a constant? look at player settings
		int[] tabs = {
			// 6299 = music tab, music disabled
			// 4445 = settings tab, music disabled
			// 12855 = ancients magic
			2423, 3917, 638, 3213, 1644, 5608, 1151, -1, 5065, 5715, 2449, 904, 147, 962,
		};
		for (int i = 0; i < tabs.length; i++) {
			send(new SwitchTabInterfaceEvent(i, tabs[i]));
		}

		// force inventories to update
		getInventory().forceRefresh();
		getEquipment().forceRefresh();
		getBank().forceRefresh();

		// force skills to update
		getSkillSet().forceRefresh();

		// run energy and the run button (the weight follows on the next tick)
		runEnergy.refresh();

		// the client may still show what was chosen before it logged in again
		setWithdrawingNotes(withdrawingNotes);
	}

	@Override
	public String toString() {
		return Player.class.getName() + " [username=" + credentials.getUsername() + ", privilegeLevel=" + privilegeLevel +"]";
	}

	/**
	 * Sets the region changed flag.
	 * @param regionChanged A flag indicating if the region has changed.
	 */
	public void setRegionChanged(boolean regionChanged) {
		this.regionChanged = regionChanged;
	}

	/**
	 * Checks if the region has changed.
	 * @return {@code true} if so, {@code false} if not.
	 */
	public boolean hasRegionChanged() {
		return regionChanged;
	}

	/**
	 * Gets the plane whose ground items the client was last sent.
	 * @return The plane, or {@link #NO_GROUND_ITEM_PLANE} before any were.
	 */
	public int getGroundItemPlane() {
		return groundItemPlane;
	}

	/**
	 * Sets the plane whose ground items the client was last sent.
	 * @param plane The plane.
	 */
	public void setGroundItemPlane(int plane) {
		this.groundItemPlane = plane;
	}

	/**
	 * Gets the areas the player was in at the end of the last tick. For where
	 * they are at this moment (they may have teleported since), ask the
	 * {@link World#getAreaMap() area map} about their position.
	 * @return The areas.
	 */
	public List<Area> getAreas() {
		return areas;
	}

	/**
	 * Gets where the player was when their areas were worked out.
	 * @return The position, or {@code null} if they have not been yet.
	 */
	public Position getAreaPosition() {
		return areaPosition;
	}

	/**
	 * Sets the areas the player is in. Only the area map does.
	 * @param areas The areas.
	 * @param position Where the player was when they were worked out.
	 */
	public void setAreas(List<Area> areas, Position position) {
		this.areas = areas;
		this.areaPosition = position;
	}

	/**
	 * Gets the player's appearance.
	 * @return The appearance.
	 */
	public Appearance getAppearance() {
		return appearance;
	}

	/**
	 * Sets the player's appearance.
	 * @param appearance The new appearance.
	 */
	public void setAppearance(Appearance appearance) {
		this.appearance = appearance;
		this.getBlockSet().add(SynchronizationBlock.createAppearanceBlock(this));
	}

	/**
	 * Gets the animations the player stands, walks and runs with.
	 * @return The movement animations.
	 */
	public MovementAnimations getMovementAnimations() {
		return movementAnimations;
	}

	/**
	 * Sets the animations the player stands, walks and runs with, and shows
	 * them to everyone if they changed.
	 * @param movementAnimations The movement animations.
	 */
	public void setMovementAnimations(MovementAnimations movementAnimations) {
		if (!this.movementAnimations.equals(movementAnimations)) {
			this.movementAnimations = movementAnimations;
			this.getBlockSet().add(SynchronizationBlock.createAppearanceBlock(this));
		}
	}

	/**
	 * Gets the prayer icon over the player's head.
	 * @return The icon: 0 protect from melee, 1 protect from missiles, 2
	 * protect from magic, 3 retribution, 4 smite, 5 redemption, or
	 * {@link #NO_PRAYER_ICON}.
	 */
	public int getPrayerIcon() {
		return prayerIcon;
	}

	/**
	 * Sets the prayer icon over the player's head, and shows it to everyone if
	 * it changed.
	 * @param prayerIcon The icon (see {@link #getPrayerIcon()}).
	 */
	public void setPrayerIcon(int prayerIcon) {
		if (this.prayerIcon != prayerIcon) {
			this.prayerIcon = prayerIcon;
			this.getBlockSet().add(SynchronizationBlock.createAppearanceBlock(this));
		}
	}

	/**
	 * Checks if a skull shows over the player's head.
	 * @return {@code true} if so.
	 */
	public boolean isSkulled() {
		return skulled;
	}

	/**
	 * Sets whether a skull shows over the player's head, with any prayer icon,
	 * and shows everyone if it changed.
	 * @param skulled {@code true} if it does.
	 */
	public void setSkulled(boolean skulled) {
		if (this.skulled != skulled) {
			this.skulled = skulled;
			this.getBlockSet().add(SynchronizationBlock.createAppearanceBlock(this));
		}
	}

	/**
	 * Asks for the player to be saved at the end of this pulse rather than
	 * with everyone else, every few minutes. For when they have given up items
	 * others can take: if the server crashed before the next save, both would
	 * have them.
	 */
	public void requestSave() {
		saveRequested = true;
	}

	/**
	 * Checks if the player is to be saved at the end of this pulse, and
	 * forgets it.
	 * @return {@code true} if they are.
	 */
	public boolean takeSaveRequest() {
		boolean requested = saveRequested;
		saveRequested = false;
		return requested;
	}

	/**
	 * Gets the player's PID: their place in the order players are processed
	 * in each tick, 0 first. It changes at every PID swap.
	 * @return The PID, or -1 if the player is not online.
	 * @see PidOrder
	 */
	public int getPid() {
		return pid;
	}

	/**
	 * Sets the player's PID. Only {@link PidOrder} does.
	 * @param pid The PID.
	 */
	void setPid(int pid) {
		this.pid = pid;
	}

	/**
	 * Gets the player's run energy and run button.
	 * @return The run energy.
	 */
	public RunEnergy getRunEnergy() {
		return runEnergy;
	}

	@Override
	boolean mayRun(boolean runningPath) {
		return runEnergy.mayRun(runningPath);
	}

	@Override
	void moved(boolean ran) {
		runEnergy.pulse(ran);

		// the weight is shown once a tick, so the client never sees one
		// half way through a change (wielding adds to the equipment before
		// it takes from the inventory)
		int shown = (int) weight;
		if (shown != shownWeight) {
			shownWeight = shown;
			send(new UpdateWeightEvent(shown));
		}
	}

	/**
	 * Gets the weight the player carries and wears.
	 * @return The weight, in kilograms (see {@link ItemWeights}).
	 */
	public double getWeight() {
		return weight;
	}

	/**
	 * Works out the weight the player carries and wears again. Called
	 * whenever the inventory or equipment changes; the client is shown the
	 * new weight, in whole kilograms, on the next tick. Each slot counts
	 * once: a stack weighs what one of its items does.
	 */
	public void updateWeight() {
		double total = 0;
		for (Item item : getInventory().getItems()) {
			if (item != null) {
				total += ItemWeights.carried(item.getId());
			}
		}
		for (Item item : getEquipment().getItems()) {
			if (item != null) {
				total += ItemWeights.worn(item.getId());
			}
		}
		weight = total;
	}

	/**
	 * Gets the player's name.
	 * @return The player's name.
	 */
	public String getName() {
		return credentials.getUsername();
	}

	/**
	 * Gets the player's name, encoded as a long.
	 * @return The encoded player name.
	 */
	public long getEncodedName() {
		return credentials.getEncodedUsername();
	}

	/**
	 * Logs the player out, if possible.
	 */
	public void logout() {
		send(new LogoutEvent());
	}

	/**
	 * Gets the game session.
	 * @return The game session.
	 */
	public GameSession getSession() {
		return session;
	}

	/**
	 * Sets the character design flag.
	 * @param designedCharacter A flag indicating if the character has been
	 * designed.
	 */
	public void setDesignedCharacter(boolean designedCharacter) {
		this.designedCharacter = designedCharacter;
	}

	/**
	 * Checks if the player has designed their character.
	 * @return A flag indicating if the player has designed their character.
	 */
	public boolean hasDesignedCharacter() {
		return designedCharacter;
	}

	/**
	 * Gets the withdrawing notes flag.
	 * @return The flag.
	 */
	public boolean isWithdrawingNotes() {
		return withdrawingNotes;
	}

	/**
	 * Sets the withdrawing notes flag, and shows the client the result.
	 * @param withdrawingNotes The flag.
	 */
	public void setWithdrawingNotes(boolean withdrawingNotes) {
		this.withdrawingNotes = withdrawingNotes;
		send(new ConfigEvent(BankConstants.WITHDRAW_AS_NOTES_CONFIG, withdrawingNotes ? 1 : 0));
	}

	@Override
	public void teleport(Position position) {
		super.teleport(position); // TODO put this in the same place as Character#teleport and WalkEventHandler!!
		interfaceSet.close(); // TODO: should this be done if size == 0?
	}

}
