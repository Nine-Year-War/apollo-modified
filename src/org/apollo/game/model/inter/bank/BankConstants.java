package org.apollo.game.model.inter.bank;

/**
 * Contains bank-related constants.
 * @author Graham
 */
public final class BankConstants {

	/**
	 * The bank window id.
	 */
	public static final int BANK_WINDOW_ID = 5292;

	/**
	 * The sidebar id.
	 */
	public static final int SIDEBAR_ID = 2005;

	/**
	 * The bank inventory id.
	 */
	public static final int BANK_INVENTORY_ID = 5382;

	/**
	 * The sidebar inventory id.
	 */
	public static final int SIDEBAR_INVENTORY_ID = 2006;

	/**
	 * The deposit box window id.
	 */
	public static final int DEPOSIT_BOX_WINDOW_ID = 4465;

	/**
	 * The id of the inventory shown in the deposit box window.
	 */
	public static final int DEPOSIT_BOX_INVENTORY_ID = 7423;

	/**
	 * The id of the sidebar shown with the deposit box: one with nothing in it
	 * that the sidebar has room for, as the inventory is in the window.
	 */
	public static final int EMPTY_SIDEBAR_ID = 197;

	/**
	 * The client config of the buttons under the bank: 0 to withdraw items as
	 * they are, 1 as notes.
	 */
	public static final int WITHDRAW_AS_NOTES_CONFIG = 115;

	/**
	 * Default private constructor to prevent instantiation.
	 */
	private BankConstants() {

	}

}
