package org.apollo.game.event.handler.impl;

import org.apollo.game.event.handler.EventHandler;
import org.apollo.game.event.handler.EventHandlerContext;
import org.apollo.game.event.impl.EquipEvent;
import org.apollo.game.model.EquipmentConstants;
import org.apollo.game.model.Inventory;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Skill;
import org.apollo.game.model.SkillSet;
import org.apollo.game.model.def.EquipmentDefinition;
import org.apollo.game.model.inv.SynchronizationInventoryListener;

/**
 * An event handler which equips items.
 * @author Graham
 */
public final class EquipEventHandler extends EventHandler<EquipEvent> {

	@Override
	public void handle(EventHandlerContext ctx, Player player, EquipEvent event) {
		if (event.getInterfaceId() == SynchronizationInventoryListener.INVENTORY_ID) {
			int slot = event.getSlot();
			if (slot < 0 || slot >= player.getInventory().capacity()) {
				ctx.breakHandlerChain();
				return;
			}

			Item item = player.getInventory().get(slot);
			if (item == null || item.getId() != event.getId()) {
				ctx.breakHandlerChain();
				return;
			}

			EquipmentDefinition equipDef = EquipmentDefinition.forId(item.getId());
			if (equipDef == null) {
				ctx.breakHandlerChain();
				return;
			}

			SkillSet skillSet = player.getSkillSet();
			if (skillSet.getSkill(Skill.ATTACK).getMaximumLevel() < equipDef.getAttackLevel()) {
				player.sendMessage("You need an Attack level of " + equipDef.getAttackLevel() + " to equip this item.");
				ctx.breakHandlerChain();
				return;
			}
			if (skillSet.getSkill(Skill.STRENGTH).getMaximumLevel() < equipDef.getStrengthLevel()) {
				player.sendMessage("You need a Strength level of " + equipDef.getStrengthLevel() + " to equip this item.");
				ctx.breakHandlerChain();
				return;
			}
			if (skillSet.getSkill(Skill.DEFENCE).getMaximumLevel() < equipDef.getDefenceLevel()) {
				player.sendMessage("You need a Defence level of " + equipDef.getDefenceLevel() + " to equip this item.");
				ctx.breakHandlerChain();
				return;
			}
			if (skillSet.getSkill(Skill.RANGED).getMaximumLevel() < equipDef.getRangedLevel()) {
				player.sendMessage("You need a Ranged level of " + equipDef.getRangedLevel() + " to equip this item.");
				ctx.breakHandlerChain();
				return;
			}
			if (skillSet.getSkill(Skill.MAGIC).getMaximumLevel() < equipDef.getMagicLevel()) {
				player.sendMessage("You need a Magic level of " + equipDef.getMagicLevel() + " to equip this item.");
				ctx.breakHandlerChain();
				return;
			}

			wear(player, slot, item, equipDef);
			ctx.breakHandlerChain();
		}
	}

	/**
	 * Puts an item on, if there is room for what comes off: nothing changes
	 * otherwise.
	 * @param player The player.
	 * @param slot The inventory slot the item is in.
	 * @param item The item.
	 * @param definition How it is worn.
	 */
	private static void wear(Player player, int slot, Item item, EquipmentDefinition definition) {
		Inventory inventory = player.getInventory(), equipment = player.getEquipment();
		int equipmentSlot = definition.getSlot();
		Item previous = equipment.get(equipmentSlot);

		if (previous != null && previous.getId() == item.getId() && item.getDefinition().isStackable()) {
			// more of the same joins what is worn, as far as there is room
			int added = Math.min(item.getAmount(), Integer.MAX_VALUE - previous.getAmount()), left = item.getAmount() - added;
			equipment.set(equipmentSlot, new Item(item.getId(), previous.getAmount() + added));
			inventory.set(slot, left == 0 ? null : new Item(item.getId(), left));
			return;
		}

		// what comes off goes where the item was, so that clicking the same
		// slots again changes back; what cannot be worn with it takes that
		// place if nothing else has, or else the first free slot
		int conflictingSlot = conflictingSlot(equipment, equipmentSlot, definition);
		Item conflicting = conflictingSlot == -1 ? null : equipment.get(conflictingSlot);
		int previousTo = previous == null ? -1 : slotFor(inventory, previous, slot);
		int conflictingTo = conflicting == null ? -1 : slotFor(inventory, conflicting, previousTo == slot ? freeSlot(inventory) : slot);
		if (!fits(inventory, previous, previousTo, slot) || !fits(inventory, conflicting, conflictingTo, slot)) {
			inventory.forceCapacityExceeded();
			return;
		}

		equipment.set(equipmentSlot, item);
		inventory.reset(slot);
		if (previous != null) {
			put(inventory, previous, previousTo);
		}
		if (conflicting != null) {
			equipment.reset(conflictingSlot);
			put(inventory, conflicting, conflictingTo);
		}
	}

	/**
	 * Gets the equipment slot of what must come off because it cannot be worn
	 * with an item: the shield for a weapon that takes both hands, and such a
	 * weapon for a shield.
	 * @param equipment The equipment.
	 * @param slot The equipment slot the item goes in.
	 * @param definition How the item is worn.
	 * @return The equipment slot, or -1 if there is none.
	 */
	private static int conflictingSlot(Inventory equipment, int slot, EquipmentDefinition definition) {
		if (definition.isTwoHanded()) {
			return EquipmentConstants.SHIELD;
		}
		Item weapon = equipment.get(EquipmentConstants.WEAPON);
		if (slot == EquipmentConstants.SHIELD && weapon != null && EquipmentDefinition.forId(weapon.getId()).isTwoHanded()) {
			return EquipmentConstants.WEAPON;
		}
		return -1;
	}

	/**
	 * Gets the inventory slot for something that comes off: its stack's, if it
	 * stacks and there is one.
	 * @param inventory The inventory.
	 * @param item What comes off.
	 * @param otherwise The slot if there is no stack.
	 * @return The slot, or -1 if there is none.
	 */
	private static int slotFor(Inventory inventory, Item item, int otherwise) {
		if (item.getDefinition().isStackable()) {
			for (int slot = 0; slot < inventory.capacity(); slot++) {
				Item there = inventory.get(slot);
				if (there != null && there.getId() == item.getId()) {
					return slot;
				}
			}
		}
		return otherwise;
	}

	/**
	 * Gets the first free slot of an inventory.
	 * @param inventory The inventory.
	 * @return The slot, or -1 if it is full.
	 */
	private static int freeSlot(Inventory inventory) {
		for (int slot = 0; slot < inventory.capacity(); slot++) {
			if (inventory.get(slot) == null) {
				return slot;
			}
		}
		return -1;
	}

	/**
	 * Checks if something that comes off fits in a slot. A stack may not be
	 * able to take it all, and the rest would be lost.
	 * @param inventory The inventory.
	 * @param item What comes off, or {@code null}.
	 * @param to The slot, or -1 if there is none.
	 * @param emptied The slot of what is put on, which will be empty.
	 * @return {@code true} if it does.
	 */
	private static boolean fits(Inventory inventory, Item item, int to, int emptied) {
		if (item == null) {
			return true;
		}
		Item there = to == -1 || to == emptied ? null : inventory.get(to);
		return to != -1 && (there == null || (long) there.getAmount() + item.getAmount() <= Integer.MAX_VALUE);
	}

	/**
	 * Puts something that came off in a slot, or on the stack in it.
	 * @param inventory The inventory.
	 * @param item What came off.
	 * @param to The slot.
	 */
	private static void put(Inventory inventory, Item item, int to) {
		Item there = inventory.get(to);
		inventory.set(to, there == null ? item : new Item(item.getId(), there.getAmount() + item.getAmount()));
	}

}
