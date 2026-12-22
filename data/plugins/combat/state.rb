# Per-character combat state, kept in Character attributes, and the helpers
# every file uses.
#
# The fight state disappears when the player logs out. The preferences and
# special energy are saved with the player (see SavedAttributes). Values are
# integers (ticks, percentages, indices), players, positions, booleans or
# small frozen arrays of those, spells (frozen Magic::Spell values), or the
# damage taken (a Credit::Taken).

require 'java'
java_import 'org.apollo.game.model.SavedAttributes'

module Combat
  module State
    NEXT_ATTACK_TICK  = 'combat.next_attack_tick'     # the tick the next attack may land on
    LAST_HIT_TICK     = 'combat.last_hit_tick'        # the tick this character was last hit
    LAST_ATTACKER     = 'combat.last_attacker'        # who last hit this character
    DAMAGE_TAKEN      = 'combat.damage_taken'         # who dealt it how much damage (see Credit in death.rb)
    LAST_COMBAT_TICK  = 'combat.last_combat_tick'     # last hit given or taken (logout lock)
    ATTACK_ANIM_TICK  = 'combat.attack_anim_tick'     # the tick of the last attack animation
    STUNNED_UNTIL     = 'combat.stunned_until'        # the tick a stun wears off
    CHASE             = 'combat.chase'                # where the target was when the chase last moved on
    CHASE_FAILED      = 'combat.chase_failed'         # [target tile, own tile, tick] of the last search that found no way
    DYING             = 'combat.dying'                # true from the killing blow to the respawn
    SPECIAL_ACTIVE    = 'combat.special_active'       # true whilst the special attack is switched on
    FROZEN_UNTIL      = 'combat.frozen_until'         # the tick a freezing spell wears off
    TELEBLOCKED_UNTIL = 'combat.teleblocked_until'    # the tick a Tele Block wears off
    CHARGED_UNTIL     = 'combat.charged_until'        # the tick a Charge spell wears off

    # The spell a staff's combat tab autocasts, and whether it is switched
    # on: kept through death, forgotten at logout (see autocast.rb).
    AUTOCAST_SPELL    = 'combat.autocast_spell'       # a Magic::Spell
    AUTOCAST_ON       = 'combat.autocast_on'          # true whilst autocasting

    # Preferences and special energy, which survive death and are saved.
    STANCE         = 'combat.stance'         # the combat tab button chosen, 0 to 3 (see weapons.rb)
    AUTO_RETALIATE = 'combat.auto_retaliate' # false when switched off
    SPECIAL_ENERGY = 'combat.special_energy' # percent, 0 to SPECIAL_ENERGY_MAX

    # How much longer a skull lasts: saved, and gone when its player dies.
    SKULL_TICKS_LEFT = 'combat.skull_ticks_left' # ticks (see skulls.rb)

    # How poisoned a character is, or how immune: saved, and gone when it
    # dies. The rest starts afresh at login (see poison.rb).
    POISON      = 'combat.poison'          # above 0 poisoned, below 0 immune
    POISON_TICK = 'combat.poison_tick'     # the tick it next hurts, or immunity next runs down
    POISONER    = 'combat.poisoner'        # the name of the player whose poison it is

    SAVED = [STANCE, AUTO_RETALIATE, SPECIAL_ENERGY, SKULL_TICKS_LEFT, POISON].freeze

    # The state of the current fight, cleared when a character respawns.
    FIGHT = [NEXT_ATTACK_TICK, LAST_HIT_TICK, LAST_ATTACKER, DAMAGE_TAKEN, LAST_COMBAT_TICK, ATTACK_ANIM_TICK,
             STUNNED_UNTIL, DYING, SPECIAL_ACTIVE, CHASE, CHASE_FAILED, FROZEN_UNTIL, TELEBLOCKED_UNTIL,
             CHARGED_UNTIL, POISON, POISON_TICK, POISONER].freeze

    SAVED.each { |key| SavedAttributes.register(key) }

    module_function

    # Reads a value, or the default if it is not set.
    def get(character, key, default = nil)
      value = character.get_attribute(key)
      value.nil? ? default : value
    end

    def set(character, key, value)
      character.set_attribute(key, value)
    end

    def clear_fight(character)
      FIGHT.each { |key| character.remove_attribute(key) }
    end
  end

  # The current game tick.
  def self.tick
    World.world.tick
  end

  def self.dying?(character)
    State.get(character, State::DYING) == true
  end

  def self.stunned?(character)
    State.get(character, State::STUNNED_UNTIL, 0) > tick
  end

  def self.auto_retaliate?(character)
    State.get(character, State::AUTO_RETALIATE) != false
  end

  LOGGER = java.util.logging.Logger.get_logger('org.apollo.plugins.combat')

  # Runs a block, logging rather than raising whatever it raises. A task
  # that serves every player (landing hits, recovery) guards each player's
  # part with it: the scheduler stops a task that raises for good, so one bad
  # hit would otherwise stop every hit in flight for the whole server.
  def self.safely(what, subject = nil)
    yield
  rescue StandardError, Java::JavaLang::Exception => e
    trace = (e.backtrace || []).first(8).join("\n  ")
    LOGGER.severe("#{what}#{subject ? " (#{subject})" : ''} failed: #{e.message}\n  #{trace}")
    nil
  end
end
