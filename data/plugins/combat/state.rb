# Per-character combat state.
#
# It is kept in Character attributes, so it is never saved and disappears when
# the player logs out. Values are integers (ticks), players or booleans.

require 'java'

module Combat
  module State
    NEXT_ATTACK_TICK = 'combat.next_attack_tick' # the tick the next attack may land on
    LAST_HIT_TICK    = 'combat.last_hit_tick'    # the tick this character was last hit
    LAST_ATTACKER    = 'combat.last_attacker'    # who last hit this character
    LAST_COMBAT_TICK = 'combat.last_combat_tick' # last hit given or taken (logout lock)
    ATTACK_ANIM_TICK = 'combat.attack_anim_tick' # the tick of the last attack animation
    DYING            = 'combat.dying'            # true from the killing blow to the respawn

    # Preferences, which survive death.
    STYLE          = 'combat.style'          # the attack style's name (see styles.rb)
    AUTO_RETALIATE = 'combat.auto_retaliate' # false when switched off

    # The state of the current fight, cleared when a character respawns.
    FIGHT = [NEXT_ATTACK_TICK, LAST_HIT_TICK, LAST_ATTACKER, LAST_COMBAT_TICK, ATTACK_ANIM_TICK, DYING].freeze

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

  def self.auto_retaliate?(character)
    State.get(character, State::AUTO_RETALIATE) != false
  end
end
