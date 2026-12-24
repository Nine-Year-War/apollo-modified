# A script to 'bootstrap' all of the other plugins, wrapping Apollo's verbose
# Java-style API in a Ruby-style API.
#
# Written by Graham.

# ********************************** WARNING **********************************
# * If you do not really understand what this is for, do not edit it without  *
# * creating a backup! Many plugins rely on the behaviour of this script, and *
# * will break if you mess it up.                                             *
# *                                                                           *
# * This is actually part of the core server and in an ideal world shouldn't  *
# * be changed.                                                               *
# *****************************************************************************

require 'java'
java_import 'org.apollo.game.event.handler.EventHandler'
java_import 'org.apollo.game.model.LoginListener'
java_import 'org.apollo.game.model.LogoutListener'
java_import 'org.apollo.game.command.PrivilegedCommandListener'
java_import 'org.apollo.game.model.Player'
java_import 'org.apollo.game.model.World'
java_import 'org.apollo.game.scheduling.ScheduledTask'

# Alias the privilege levels.
RIGHTS_ADMIN    = Player::PrivilegeLevel::ADMINISTRATOR
RIGHTS_MOD      = Player::PrivilegeLevel::MODERATOR
RIGHTS_STANDARD = Player::PrivilegeLevel::STANDARD

# Extends the (Ruby) String class with a method to convert a lower case,
# underscore delimited string to camel-case.
class String
  def camelize
    gsub(/(?:^|_)(.)/) { $1.upcase }
  end
end

# A CommandListener which executes a Proc object with two arguments: the player
# and the command.
class ProcCommandListener < PrivilegedCommandListener
  def initialize(rights, block)
    super rights
    @block = block
  end

  def executePrivileged(player, command)
    @block.call player, command
  end

  # Where the command is defined, for whoever finds its name taken.
  def toString
    @block.source_location.join(':')
  end
end

# An EventHandler which executes a Proc object with three arguments: the chain
# context, the player and the event. If that is not the plugin's own block but
# one that calls it, the plugin's own is the source.
class ProcEventHandler < EventHandler
  def initialize(block, source = block)
    super() # required (with brackets!), see http://jira.codehaus.org/browse/JRUBY-679
    @block = block
    @source = source.source_location.join(':')
  end

  def handle(ctx, player, event)
    @block.call ctx, player, event
  end

  # Where the plugin's own block is, for the log when it fails.
  def toString
    @source
  end
end

# A LoginListener which executes a Proc object with one argument: the player.
class ProcLoginListener
  include LoginListener

  def initialize(block)
    @block = block
  end

  def playerLoggedIn(player)
    @block.call player
  end
end

# A LogoutListener which executes a Proc object with one argument: the player.
class ProcLogoutListener
  include LogoutListener

  def initialize(block)
    @block = block
  end

  def mayLogOut(player)
    @block.call(player) != false
  end
end

# A ScheduledTask which executes a Proc object with one argument (itself).
class ProcScheduledTask < ScheduledTask
  def initialize(delay, immediate, block)
    super delay, immediate
    @block = block
  end

  def execute
    @block.call self
  end
end

# Schedules a ScheduledTask. Can be used in two ways: passing an existing
# ScheduledTask object or passing a block along with one or two parameters: the
# delay (in pulses) and, optionally, the immediate flag.
#
# If the immediate flag is not given, it defaults to false.
#
# The ScheduledTask object is passed to the block so that methods such as
# setDelay and stop can be called. execute MUST NOT be called - if it is, the
# behaviour is undefined (and most likely it'll be bad).
def schedule(*args, &block)
  if block_given?
    if args.length == 1 or args.length == 2
      delay = args[0]
      immediate = args.length == 2 ? args[1] : false
      World.world.schedule ProcScheduledTask.new(delay, immediate, block)
    else
      raise "invalid combination of arguments"
    end
  elsif args.length == 1
    World.world.schedule args[0]
  else
    raise "invalid combination of arguments"
  end
end

PLUGIN_LOGGER = java.util.logging.Logger.get_logger('org.apollo.plugins')

# Runs a block, logging whatever goes wrong in it instead of raising it, and
# returns what the block returns (nil if it went wrong).
#
# Use it where one task serves many players, both around each player's part, so
# that one player's trouble is not everyone's, and around the whole of it: the
# scheduler stops a task that raises, for good.
#
#   schedule(1) { |task| safely('healing') { heal_all } }
#
#   def heal_all
#     players.each { |player| safely('healing', player) { heal(player) } }
#   end
#
# It rescues everything on purpose, not only a StandardError: a script that
# recurses for ever, or Java code missing a method, raises an Error. (In JRuby
# an Exception covers Java's Throwables too.)
def safely(what, subject = nil)
  yield
rescue Exception => e
  log_failure(what, subject, e)
  nil
end

# Logs that something failed, whatever that something is: describing it may go
# wrong as well.
def log_failure(what, subject, error)
  trace = (error.backtrace || []).first(8).join("\n  ")
  PLUGIN_LOGGER.severe("#{what}#{subject ? " (#{subject})" : ''} failed: #{error.class}: #{error.message}\n  #{trace}")
rescue Exception
  PLUGIN_LOGGER.severe("#{what} failed, and so did describing how")
end

# Defines some sort of action to take upon an event. The following 'kinds' of
# event are currently valid:
#
#   * :command
#   * :event
#   * :button
#   * :login
#   * :logout
#   * :player_option
#   * :enter_area
#   * :leave_area
#
# A command takes one or two arguments (the command name and optionally the
# minimum rights level to use it). The minimum rights level defaults to
# STANDARD. The block should have two arguments: player and command. A name can
# only be used once, whatever its capitals: a second command of the same name
# raises, and the server does not start until one of them is renamed or gone.
#
# An event takes no arguments. The block should have three arguments: the chain
# context, the player and the event object. If it raises, that is logged and the
# plugins after it get the event all the same. A block that is to keep an event
# from those after it calls ctx.break_handler_chain, before anything that may
# go wrong.
#
# A button takes one argument (the id). The block should have one argument: the
# player who clicked the button. The client switches the setting of some buttons
# itself (a prayer, an attack style) before it tells the server. A block for one
# of those always answers with a ConfigEvent, also when it agrees: the last one
# sent is what the client is put back to when a click gets lost.
#
# A login takes no arguments. The block should have one argument: the player,
# and runs on the game thread at the start of the first pulse after login.
#
# A logout takes no arguments. The block should have one argument: the player
# who wants to leave, by the logout button or because their connection closed.
# If it returns false they stay in the world, for up to a minute if their
# connection has closed; they are asked about again every tick.
#
# A player option takes one argument: the right-click option slot (1-5) set
# with SetPlayerActionEvent. The block should have two arguments: the player
# who chose the option and the player they chose it on.
#
# Entering or leaving an area takes one argument: the area's name (see the
# areas plugin). The block should have two arguments: the player and the area.
# It runs on the game thread once the tick's movement is over, however the
# player came or went: logging in enters an area, logging out leaves it.
def on(kind, *args, &block)
  case kind
    when :command       then on_command(args, block)
    when :event         then on_event(args, block)
    when :button        then on_button(args, block)
    when :login         then on_login(args, block)
    when :logout        then on_logout(args, block)
    when :player_option then on_player_option(args, block)
    when :enter_area    then on_area_change(:enter_area, args, block) { |_left, entered| entered }
    when :leave_area    then on_area_change(:leave_area, args, block) { |left, _entered| left }
    else raise "unknown event type"
  end
end

# Defines an action to be taken when a player logs in.
def on_login(args, proc)
  if args.length != 0
    raise "login takes no arguments"
  end

  $ctx.add_login_listener ProcLoginListener.new(proc)
end

# Defines a check of whether a player may log out.
def on_logout(args, proc)
  if args.length != 0
    raise "logout takes no arguments"
  end

  $ctx.add_logout_listener ProcLogoutListener.new(proc)
end

# Defines an action to be taken when a player chooses a right-click option on
# another player. Options naming a player who has since logged out, or the
# player themselves, are ignored.
def on_player_option(args, proc)
  if args.length != 1 or not (1..5).include?(args[0].to_i)
    raise "player_option must have one argument: the option slot (1-5)"
  end

  slot = args[0].to_i

  chosen = lambda do |ctx, player, event|
    if event.option == slot
      target = World.world.player_repository.get(event.index)
      proc.call(player, target) unless target.nil? or target == player
    end
  end
  on_event [:player_action], chosen, proc
end

# Defines an action to be taken when a player enters or leaves an area. The
# block given picks which of the areas they have left and entered count.
def on_area_change(kind, args, proc, &areas)
  if args.length != 1
    raise "#{kind} must have one argument: the area's name"
  end

  name = args[0].to_s

  World.world.area_map.add_listener do |player, left, entered|
    area = areas.call(left, entered).find { |changed| changed.name == name }
    proc.call(player, area) if area
  end
end

# Defines an action to be taken upon a button press.
def on_button(args, proc)
  if args.length != 1
    raise "button must have one argument"
  end

  id = args[0].to_i

  clicked = lambda do |ctx, player, event|
    if event.interface_id == id
      proc.call player
    end
  end
  on_event [:button], clicked, proc
end

# Defines an action to be taken upon an event.
# The event can either be a symbol with the lower case, underscored class name
# or the class itself. The source is the plugin's own block, if the one given
# only calls it.
def on_event(args, proc, source = proc)
  if args.length != 1
    raise "event must have one argument"
  end

  evt = args[0]
  if evt.is_a? Symbol
    evt = Java::OrgApolloGameEventImpl.const_get("#{evt.to_s.camelize}Event")
  end

  # Java proxy classes (e.g. ObjectActionEvent) must be handed to Java as the
  # underlying java.lang.Class.
  evt = evt.java_class if evt.is_a? Module

  $ctx.add_last_event_handler evt, ProcEventHandler.new(proc, source)
end

# Defines an action to be taken upon a command.
def on_command(args, proc)
  if args.length != 1 and args.length != 2
    raise "command event must have one or two arguments"
  end

  rights = RIGHTS_STANDARD
  if args.length == 2
    rights = args[1]
  end

  $ctx.add_command_listener args[0].to_s, ProcCommandListener.new(rights, proc)
end
