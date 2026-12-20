# Per-character combat state, kept in Character attributes.
#
# The fight state disappears when the player logs out. The preferences and
# special energy are saved with the player (see SavedAttributes). Values are
# integers (ticks, percentages, indices), players or booleans.

require 'java'
java_import 'org.apollo.game.model.SavedAttributes'

module Combat
  module State
    NEXT_ATTACK_TICK = 'combat.next_attack_tick' # the tick the next attack may land on
    LAST_HIT_TICK    = 'combat.last_hit_tick'    # the tick this character was last hit
    LAST_ATTACKER    = 'combat.last_attacker'    # who last hit this character
    LAST_COMBAT_TICK = 'combat.last_combat_tick' # last hit given or taken (logout lock)
    ATTACK_ANIM_TICK = 'combat.attack_anim_tick' # the tick of the last attack animation
    STUNNED_UNTIL    = 'combat.stunned_until'    # the tick a stun wears off
    CHASE            = 'combat.chase'            # where the target was when the chase path was found
    CHASE_FAILED     = 'combat.chase_failed'     # true if no path reached it
    DYING            = 'combat.dying'            # true from the killing blow to the respawn
    SPECIAL_ACTIVE   = 'combat.special_active'   # true whilst the special attack is switched on

    # Preferences and special energy, which survive death and are saved.
    STANCE         = 'combat.stance'         # the combat tab button chosen, 0 to 3 (see weapons.rb)
    AUTO_RETALIATE = 'combat.auto_retaliate' # false when switched off
    SPECIAL_ENERGY = 'combat.special_energy' # percent, 0 to SPECIAL_ENERGY_MAX

    SAVED = [STANCE, AUTO_RETALIATE, SPECIAL_ENERGY].freeze

    # The state of the current fight, cleared when a character respawns.
    FIGHT = [NEXT_ATTACK_TICK, LAST_HIT_TICK, LAST_ATTACKER, LAST_COMBAT_TICK, ATTACK_ANIM_TICK,
             STUNNED_UNTIL, DYING, SPECIAL_ACTIVE, CHASE, CHASE_FAILED].freeze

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
end
