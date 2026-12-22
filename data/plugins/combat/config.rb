# Combat settings: rules, timings, client ids and experience rates. All of it
# is content, so tune freely. Timings are in game ticks of 600 ms.
#
# Client ids (interfaces, configs, buttons) come from the 377 cache; dump them
# with org.apollo.tools.InterfaceDumper.

require 'java'
java_import 'org.apollo.game.model.Position'

module Combat
  # Where players reappear after dying (Lumbridge).
  RESPAWN_POSITION = Position.new(3222, 3218, 0)

  # The right-click option slot used for "Attack". Slot 1 is the one the 317
  # client sends as opcode 128.
  ATTACK_OPTION = 1

  DEATH_ANIMATION = 836

  # Ticks from the killing blow to the respawn: the death animation starts on
  # the first; on the last the player's items land and they respawn.
  DEATH_TICKS = 5

  # What a player who dies leaves for their killer, whatever else they lose.
  BONES = 526

  # How many of their items, the most valuable, a player without a skull
  # keeps when they die.
  KEPT_ITEMS = 3

  # How long a skull lasts, and how long the player attacked may fight back
  # without getting one: 20 minutes.
  SKULL_TICKS = 2000

  # How often skulls are counted down: they last to within 6 seconds.
  SKULL_COUNT_TICKS = 10

  # How long without a hit before the damage a player has taken no longer
  # counts towards who gets their items: a minute.
  DAMAGE_MEMORY_TICKS = 100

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

  # Magic experience per point of damage a spell deals, on top of the
  # spell's own experience for casting it.
  MAGIC_EXPERIENCE_PER_DAMAGE = 2.0

  # Special attack energy, in percent: the maximum, and how much comes back
  # and how often.
  SPECIAL_ENERGY_MAX = 100
  SPECIAL_RESTORE_AMOUNT = 10
  SPECIAL_RESTORE_TICKS = 50

  # How often stats recover: Hitpoints heal by one, and other boosted or
  # drained stats move one level back towards normal (Prayer excepted).
  RECOVERY_TICKS = 100

  # The chance an arrow, bolt or thrown weapon breaks rather than landing
  # under its target.
  AMMO_BREAK_CHANCE = 0.2

  # How long a stunned character cannot move or attack.
  STUN_TICKS = 3

  # How long after a freezing spell wears off its victim cannot be frozen
  # again.
  FREEZE_IMMUNITY_TICKS = 5

  # How many characters a burst or barrage can hit in multi-way combat: its
  # target, and others on the tiles round it.
  AREA_SPELL_TARGETS = 9

  # How often poison hurts, and how often immunity to it is counted down: 18
  # seconds.
  POISON_TICKS = 30

  # How many times poison hits for an amount before it hits for one less.
  POISON_HITS_PER_DAMAGE = 5

  # What a poisoned weapon's first hit of poison deals, by the mark after the
  # weapon's name: (p) weapon poison, (+) and (s) the two stronger ones,
  # which players call p+ and p++, and (kp) a spear's karambwan paste.
  MELEE_POISON = { 'p' => 4, '+' => 5, 's' => 6, 'kp' => 6 }.freeze
  RANGED_POISON = { 'p' => 2, '+' => 3, 's' => 4 }.freeze

  # The chance a hit that does damage poisons.
  MELEE_POISON_CHANCE = 0.25
  RANGED_POISON_CHANCE = 0.125
  SPELL_POISON_CHANCE = 0.25

  # The dragon scimitar's special: how long its victim cannot run. 17 ticks
  # is 10.2 seconds, the nearest to 10.
  SEVER_NO_RUN_TICKS = 17

  # The abyssal whip's special: the chance it hits the maximum (otherwise it
  # hits 0).
  ALL_OR_NOTHING_CHANCE = 0.5

  # The sidebar tab that shows the weapon's combat options.
  COMBAT_TAB = 0

  # How big the weapon looks on the combat tab: a percentage of the item's
  # icon zoom, so higher is smaller.
  WEAPON_MODEL_ZOOM = 200

  # Client configs (varps) the combat interfaces read.
  module Configs
    ATTACK_STYLE   = 43  # the selected attack style button, 0 to 3, top to bottom (-1 none, when autocasting)
    AUTOCAST       = 108 # the staff tab's spell: 0 none chosen, 2 chosen, 3 chosen and autocasting
    AUTO_RETALIATE = 172 # 0 on, 1 off
    SPECIAL_ENERGY = 300 # special attack energy in tenths of a percent, 0 to 1000
    SPECIAL_ACTIVE = 301 # 1 whilst the special attack is switched on
  end

  # The auto retaliate buttons on the player controls tab (interface 147).
  AUTO_RETALIATE_ON_BUTTON = 150
  AUTO_RETALIATE_OFF_BUTTON = 151

  # The equipment tab's bonus text components, by bonus (see equipment.rb).
  BONUS_TEXT = {
    stab: [1675, 'Stab'], slash: [1676, 'Slash'], crush: [1677, 'Crush'], magic: [1678, 'Magic'],
    ranged: [1679, 'Range'], defence_stab: [1680, 'Stab'], defence_slash: [1681, 'Slash'],
    defence_crush: [1682, 'Crush'], defence_magic: [1683, 'Magic'], defence_ranged: [1684, 'Range'],
    strength: [1686, 'Strength'], prayer: [1687, 'Prayer'],
  }.freeze

  # Prototype default: players can fight anywhere, so combat can be tried in
  # Lumbridge. Admins toggle it with ::pvp; when off, only the Wilderness
  # allows combat, with the usual level-range rule (see rules.rb).
  @pvp_everywhere = true

  class << self
    attr_accessor :pvp_everywhere
  end
end
