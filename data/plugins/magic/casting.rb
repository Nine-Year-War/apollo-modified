# What casting a spell needs: the spellbook it is in, the levels, a staff
# for some, and the runes. The combat plugin asks before every cast (a fight
# goes on until the runes run out) and uses the runes up when it casts.

require 'java'
java_import 'org.apollo.game.model.EquipmentConstants'
java_import 'org.apollo.game.model.Skill'

module Magic
  NOT_IN_BOOK = "You can't cast that spell from this spellbook."
  LEVEL_TOO_LOW = 'You need a %s level of %d to cast this spell.'
  NEEDS_STAFF = 'You need to be wielding %s to cast this spell.'
  NOT_ENOUGH_RUNES = 'You do not have enough %s runes to cast this spell.'

  module_function

  # Why a player cannot cast a spell now, or nil if they can.
  def refusal(player, spell)
    return NOT_IN_BOOK unless spell.book == Spellbooks.book(player)

    refusal = level_refusal(player, spell)
    return refusal if refusal
    return format(NEEDS_STAFF, spell.staff.name) if spell.staff and not wielding?(player, spell.staff)

    rune = Runes.missing(player, spell.runes)
    format(NOT_ENOUGH_RUNES, Runes.name(rune)) if rune
  end

  # Why a player's levels are too low for a spell, or nil. Levels are
  # current ones, as the client checks them: a lowered Magic level can put a
  # spell out of reach.
  def level_refusal(player, spell)
    skills = player.skill_set
    return format(LEVEL_TOO_LOW, 'Magic', spell.level) if skills.get_skill(Skill::MAGIC).current_level < spell.level

    skill, level = spell.skills.find { |id, needed| skills.get_skill(id).current_level < needed }
    format(LEVEL_TOO_LOW, Skill.get_name(skill), level) if skill
  end

  # Uses up the runes a spell is cast with.
  def use_runes(player, spell)
    Runes.use(player, spell.runes)
  end

  # Whether a player wields one of a staff's items.
  def wielding?(player, staff)
    weapon = player.equipment.get(EquipmentConstants::WEAPON)
    !weapon.nil? and staff.ids.include?(weapon.id)
  end
end
