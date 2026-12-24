# Changelog

Versions are numbered Version.Phase.Step, with a letter for how far along the
step is: S (started), U (unfinished) or F (finished). So 1.0.5F is version 1,
phase 0, step 5, finished. The newest is first.

## apollo-mod 1.0.6S — started

The rest of magic, poison, and combat with more than two sides. Players now
fight only in the Wilderness, and Edgeville is home. Passwords can no longer be
read from the save files, and one player's trouble, or one plugin's mistake, no
longer stops the server for everyone.

**Before you update:** copy `data/savedGames`, as older servers cannot read the
new files, and add `connections.per.address` to a `data/server.properties` of
your own. The server does not start without it.

### Poison

- **Poison**: hurts every 18 seconds, less and less, until it wears off, is
  cured, or kills. Poisoned melee weapons, arrows, bolts and thrown weapons
  inflict it by the mark after their names, and smoke spells now do too.
  Anything else can: `Combat::Poison.inflict(victim, damage, source)`.
- A kill by poison is the poisoner's. Poison and immunity to it are saved.
- **Antipoison, superantipoison, antidote+ and antidote++** can be drunk:
  each cures, and keeps poison off for a while.

### Multi-way combat

- **Areas** (the new areas plugin): named parts of the map with properties,
  which may overlap, and `on :enter_area` and `on :leave_area` for plugins.
  Made for minigames: arenas, safe spots and no-teleport zones are a line
  each.
- **The Wilderness's multi-way zones**, where any number may fight one. The
  client shows the crossed swords there, and the Wilderness level, which now
  counts in the dungeons below it too.
- **Bursts and barrages hit up to nine players** in multi-way combat, each
  with its own roll, damage and effect, so one Ice Barrage can freeze a
  crowd. **Retribution** hits everyone next to its player.
- Single-way combat is asked about before every attack, not only when a
  fight starts: a crowd cannot follow its victim out of a multi-way area.

### Fighting only in the Wilderness

- **Players can only fight in the Wilderness**, and in arenas. It was allowed
  everywhere for testing: `@pvp_everywhere` in the combat plugin's
  `config.rb`, or `::pvp`, still allows that.
- **"Attack" is on the right-click menu only where players can fight.**
- **A fight ends when either player steps out.** Whoever's turn comes first
  on a tick has already moved, as in the rest of combat: a target who gets
  out before their attacker's turn is not hit. What is already in the air
  still lands, but the one it hits does not turn back to fight. Retribution
  does not reach over the edge either.
- **Walking in stops at the edge with a warning**, the game's own, and then
  asks: go in, go in and never be warned again (saved), or stay. Going in
  carries on to where the player had clicked.
- **Teleporting in warns the same way**, before anything happens. A spell uses
  its runes only once the player has agreed to go. Admin `::tele` asks too.

### The save file

- **Passwords cannot be read back from the files.** Only a salted hash
  (PBKDF2-HMAC-SHA256, 600,000 rounds) is saved, and the password itself is
  forgotten once it has been checked. The work each hash takes is saved with
  it, so it can be raised later: older hashes are redone at login. Passwords
  still ignore case, as the game's did.
- **Files have a format number.** Files from before, with or without saved
  attributes, load as they did, and are converted when their player logs in.
  **Until then they still hold the password as it was typed.**
- A file from a newer server is refused, not half read and overwritten. A
  server from before this one cannot read the new files: keep a copy of
  `data/savedGames` if you may go back.
- **`::changepassword`** takes the current password and a new one, of 5 to 20
  characters the login screen can type. It is saved at once.
- What a plugin saved with a player is kept while the plugin is missing. It
  used to be lost at the next save.
- Fixed: a file cut short in the middle of its last text loaded with half of
  it. It is refused now, as any other damaged file is.

### Keeping the server running

- **A plugin's mistake costs one player one action.** Whatever goes wrong is
  caught and logged wherever the engine calls a plugin, a Java `Error` (endless
  recursion, a missing method) as well as an exception: login, logout and area
  hooks, windows closing, actions stopping, changes to items and skills, tasks
  and saves. An `Error` in a logout hook used to stop the game for everyone, on
  every tick. One in a hit stopped every later hit on the server from landing.
- **Nothing that serves everyone stops for one of them.** Each step of a tick,
  and each player's part in it, stands on its own: packets, updates, leaving,
  saving. So do the tasks behind hits, poison, skulls, prayer drain and special
  energy, which run again on the next tick whatever happens on this one.
- Fixed: if the work of updating players could not be shared out among the
  threads, the game waited for it for ever.
- **`safely('what', player) { ... }`** is there for every plugin: use it where
  one task serves many players, round each player's part and round the whole.
  It replaces `Combat.safely` and the prayer plugin's own, which let an `Error`
  through.
- **Every death ends in a respawn**, whatever goes wrong with it on the way. A
  hit that takes a player's last hitpoint always starts their death: a mistake
  between the two left them standing there, dead and unable to do anything.
- **One address can only take its share** (`AddressLimits`): 30 connections at
  once and 120 a minute, set by `connections.per.address` in
  `data/server.properties`. After ten wrong passwords it cannot log in for the
  rest of the minute. One computer could slow logins down for everyone, or use
  up the server's memory. **The setting must be there**: add it to a file of your
  own. Set it to 0 if all your players come through one proxy.
- **Guessing at a player's password no longer keeps them out.** Each guess held
  their name while it was checked, so with enough of them the player was told
  they were already logged in.
- **A connection has 30 seconds to log in**, and two minutes to fetch a file from
  JAGGRAB or HTTP. Sending a byte now and then kept one open for ever.
- One client can have 50 files waiting to be sent, and 1000 logins can wait their
  turn. The real client never has more than 20 files outstanding, and it asks
  again for any it does not get.
- **A client that does not read what it is sent is cut off** once 512 KB is
  waiting for it. It could use up the memory every connection shares, and with
  it everyone's. The most the real client asks for at once is under 400 KB. A
  JAGGRAB or HTTP connection serves one file, as it always closed after one.
- **A plugin that fails on a click does not keep it from the others.** Every
  plugin after it used to miss that click: with a mistake in the combat tab's
  script, the logout button stopped working too. The log says which script
  failed, and on which line it starts listening. The server's own checks, such
  as whether an object is really there, still stop a click if they fail, so
  that no plugin gets one that was not checked (`EventHandlerChain`).
- **Login hooks run before the player's first packet.** A command sent quickly
  enough used to be handled before plugins had set the player up.

### Clicks that get lost

- Fixed: **an item dragged whilst teleporting or dying**, or in a burst of more
  than ten clicks on one tick, stayed where the client had put it and not where
  the server had it. Clicks on it then did nothing. The client is put right now.
- Fixed: **a prayer clicked in such a burst could look on when it was off**, or
  off when it was on, until it was clicked again. So could an attack style, auto
  retaliate, running, and withdrawing as notes. The client lights those by
  itself before it tells the server. It is put right on the same tick now, also
  if a plugin fails on the click. What only the client knows, such as the
  volume of the music, stays as the player set it.
- Fixed: a window closed in such a burst stayed open on the server. After the
  Wilderness's warning, its question did not appear.
- Fixed: the bank still showed "Note" after logging in again, and gave items.
- For plugins: a button that the client lights by itself is always answered with
  a `ConfigEvent`, also when the server agrees.

### Commands

- **`::maxbank`**, for every player: raises each item listed in
  `data/maxbank.txt` to 1,000,000 in their bank. It takes nothing away, and
  says so if the bank has no room for some of them. The list is read when the
  server starts, and a line in it that is not an item stops the start.
- **Two commands cannot have the same name.** The second used to replace the
  first without a word, even `::credits` or `::changepassword`. Now the server
  does not start, and says which scripts, and which lines, have the two. Rename
  one, or remove its plugin. Capitals make no difference, whatever language the
  computer is set to.

### Items and healing

- **Switching gear works as in the game**: what comes off goes to the slot of
  what is put on, not to the first free one, so clicking the same slots again
  switches back. A shield and a two-handed weapon change places even with a
  full inventory. Only taking off both a weapon and a shield needs a free slot.
- **Healing is part of the engine again** (`SkillNormalizationTask`), as it was
  in the original Apollo. Hitpoints heal, boosts wear off and drained skills
  come back whatever plugins are loaded, at the same speed as before. Content
  can make a skill recover rapidly (`SkillSet#setRapidRecovery`), as Rapid Heal
  and Rapid Restore do.

### Edgeville

- **New players start in Edgeville**, just west of the bank, **and the dead
  come back there** (`GameConstants.HOME`).
- **`::home`** teleports there, with a spell's animation, delay and limits: not
  when Tele Blocked, nor above level 20 in the Wilderness. It is also refused
  for 10 seconds after a fight, which a spell is not.
- **The bank's deposit box works**: deposit 1, 5, 10, all or X, and drag items
  about in it.

### Magic

- **Every spell that is not cast in a fight**, 35 of them: the teleports of
  both spellbooks, Teleother, Low and High Level Alchemy, Superheat Item, the
  six Enchants, charging orbs, Bones to Bananas and Peaches, and Telekinetic
  Grab. Every button on both spellbooks now does something.
- **Teleports** can be used by any plugin (`Magic::Teleports.teleport`), with
  a block to take what they cost. Tele Block and the Wilderness above level 20
  stop them.
- Watchtower and Ape Atoll Teleport land on the ground until ladders can be
  climbed.

### Engine

- `AreaMap`: which areas a tile or a player is in. A question costs the same
  however many areas there are, and a player costs one only when they move.
- `Inventory#transact`: a change of several steps that happens whole or not
  at all.
- `Character#setBusyUntil`: busy with something that cannot be broken off.
  The server ignores all but buttons and chat meanwhile, as when dying.
- `WalkingQueue#cutBefore`: ends a path before a tile, and gives back the rest.
- `InterfaceSet#openDialogue`: an interface in place of the chat box.
- `World#sendGraphic` (a graphic on a tile) and `World#getPlayersNear`.
- Packets: spells on items (237), items on the ground (181) and objects (35);
  the crossed swords (61), overlays (208), choosing a tab (106), chat
  box interfaces (164) and graphics on tiles.

### Fixes

Four things the 317 client showed to be wrong:

- **The first option of every object did nothing**: deposit boxes, altars,
  rocks. The packet (132) holds x, the object's id, then y; the last two were
  read the wrong way round.
- **Bank slots from 128 on showed the wrong items** when one changed. Their
  numbers were sent without the bit that says they take two bytes
  (`GamePacketBuilder#putSmart`). `GamePacketReader` read such numbers wrongly
  too, though nothing used it yet.
- **Players jumped on other players' screens** when they crossed into a part
  of the map their own client had to load. It counted as a teleport for
  everyone; now it does only for their own client.
- **A client that lost its connection was thrown out** ("already logged in")
  if it came back before the server had noticed. It is told to wait and try
  again, which it does by itself. A fight that keeps the player in the world
  for longer than it keeps trying still shuts them out.

And one that using every plugin on the whole server showed:

- **Hitting a training dummy gave no experience**, nor said when there was
  nothing more to learn from it. It called a method that does not exist.

And one that the simulated clients showed, now that they light buttons as the
real one does:

- **`::style` on a staff that was autocasting** said you fought with the staff,
  and went on casting. It stops the casting now, as the buttons do.

### Tests

- 515 tests. New: `TestAreaMap`, `TestMultiCombat`, `TestWilderness`,
  `TestPoison`, `TestUtilitySpells`, `TestPlacesOnTheMap`, `TestSlowClients`,
  `TestRequestWorker`, `TestSkillNormalizationTask`, `TestPasswordHash`,
  `TestAction`, `TestLogins`, `TestAddressLimits`, `TestUpdateDispatcher`,
  `TestServerConfig`, `TestSynchronizers`, `TestParallelClientSynchronizer`,
  `TestCommandDispatcher`, `TestEventHandlerChain`, `TestGameSession` and
  `TestServerPlugins`.
- `TestServer` loses a click on every button in the cache that the client lights
  by itself, and then sends clicks in random bursts, for 1,000 ticks and from
  another thread: the client always ends up showing what the server has.
- `TestServerPlugins` uses every command and every other hook of the plugins on
  the whole server, as a client does. A new hook that no test there uses fails
  it, with the line. `TestServer` has `::changepassword` now too, as the real
  server does.
- `TestBinaryPlayerFiles` loads files of every format, and one cut short at
  every length. `TestPluginFaults` has the calls that plugins make in a killing
  blow go wrong one at a time, about 1,300 of them, by sword, arrow, spell and
  poison: each time the victim comes back to life, nothing is doubled, and the
  next hit lands.
- Two hundred and ninety safeguards were taken out one at a time, and a test
  failed for all but one, which a second safeguard covers.

### Documentation

- The README lists the useful commands, administrators' too, and says how
  long dropped items last. The plugins' guides say what depends on what, and
  which special attacks and armour sets are still missing.

### The 377 protocol is frozen

- The code for clients that speak the 377 protocol stays as it is, unfinished.
  Nothing new is built or tested for it. The 377 game files are still the ones
  the server uses.

### Under load

- With 20 clients loading files and one that asks without ever reading, on a
  server given only 160 MB of memory: none of the 20 is cut off, and they are
  served as fast as without it.
- With one computer doing its worst (a hundred idle connections or downloads,
  sixty players logging in over and over, files asked for and never read): nobody
  else loses a connection or is kept from logging in. The slowest login took two
  and a half seconds, in the first rush of the sixty.
- With 2000 players: all of them moving costs the areas about 2 ms a tick;
  250 Ice Barrages hitting nine each on one tick, 28 ms, and their hits
  landing 6 ms; poison hurting all 2000 on one tick, 15 ms; 2000 High Level
  Alchemies on one tick, 22 ms; all 2000 clicking into the Wilderness on one
  tick, 8 ms, and clicks elsewhere 1 ms. A tick has 600 ms.
- Checking a password takes about 55 ms, never on the game thread. With 2000
  players crowded into one map square, and logins checking as many as they
  can (about 40 a second), a tick goes from 22 ms to 30 ms.
- Players who leave poisoned, frozen, fighting, half-way through a teleport
  or a password change, or with an offer open are all freed from memory.

## apollo-mod 1.0.5F — finished

The last two goals of 1.0.5F: skulling, and what dying costs.

### Skulls

- **Attacking first skulls a player for 20 minutes**, with any combat style,
  splashes included. Attacking someone new starts the 20 minutes again;
  fighting back never skulls. The skull shows over the player's head with
  any prayer's icon (`Player#setSkulled`), and goes when they die.
- The time left is saved, and does not run down whilst the player is away.
  Logging out does not turn the player attacked into the aggressor.

### Death

- **Dying costs a player their items.** They keep the 3 most valuable (none
  if skulled), and one more with **Protect Item**, which now works. The rest
  lands where they died, with their bones, as they respawn.
- **The items belong to whoever dealt the most damage**, not to whoever
  lands the last blow, and so does "You have defeated". Damage is forgotten
  once the victim has gone a minute unhurt.
- **Items that cannot be traded are nobody else's**, whether dropped or lost
  by dying: only their owner sees them on the ground. The cache does not say
  which they are, so `data/untradeable-items.txt` lists them (454).
- **A dying player can do nothing with their items.** Between the killing
  blow and the respawn, everything they send but buttons and chat is
  ignored: they could have dropped, banked or taken off what they were about
  to lose. An open window is closed.
- **Closing the client does not save them either.** A player whose client has
  gone leaves the world after a minute at most, but not whilst dying: they
  would have been saved with everything.
- **A player who has lost items is saved at the end of that tick**
  (`Player#requestSave`), not up to 5 minutes later. If the server crashed
  after someone took the items, both would have had them.
- Items that find no room on a full tile land on the nearest tiles that can
  be walked to.

### Fixes

- Deaths took a tick longer than `DEATH_TICKS` says: the animation started
  2 ticks after the killing blow and the respawn came after 6. They now take
  1 and 5.

### Tests

- 279 tests. `TestDeath` covers skulls and deaths, and checks after 200
  random deaths that every item is accounted for; `TestServer` fights one to
  the end through real sessions. Ten of the safeguards were taken out one at
  a time, and a test failed for each.

## apollo-mod 1.0.5U — unfinished

Magic combat and ground items, two of the 1.0.5F goals: every combat spell
of both spellbooks and autocasting; items dropped, taken and left by fights;
and fixes to inventories and the bank so no item is ever made or lost at
the edge of a stack. Then an audit of the whole server: saving and logging
out were rebuilt, and what clients send is checked.

### Saving and logging out

- **Logging out could make items.** A player was saved by another thread
  while the game went on: a drop sent just before leaving was handled in the
  same tick, so the item could be both in the save and on the ground (8 times
  in 2000 tries). Now a player is copied on the game thread as they leave the
  world, and only the copy is written by another thread (`PlayerSaver`'s
  `capture`, and `PlayerSave`).
- **A name is claimed from before its save is read until after its last save
  is written** (`LoginService`). Logging in while the last save was on its
  way could load the one before it, and two logins at once could both load.
- **Saves are written whole**: to a temporary file, forced to the disk, then
  moved into place. A crash or a full disk leaves the last save as it was. A
  save that fails is tried three times. The format has not changed.
- **Everyone is saved every 5 minutes**, all on the same tick, and when the
  server stops, which waits for the saves. Before, players were only saved
  as they logged out, so a crash cost them everything since they logged in,
  and nothing waited for the saves of those still online at a stop.
- **Closing the client is no way out of a fight.** The logout lock only
  applied to the logout button. A player whose client has gone stays in the
  world until they could have logged out, for at most a minute. Plugins can
  keep a player with `on :logout`.
- **Names** are 1 to 12 letters, digits, spaces and underscores, with neither
  of the last two at an end. "Bob" and "bob " shared a save file but could
  both be online; so could "mod ash" and "mod_ash".
- A window open at logout is closed first, so whatever it holds is given
  back before the save. A player who has left forgets who they fought, so
  players are no longer kept in memory by those who knew them.
- The empty JDBC saver and loader are gone: the saver threw players away
  without a word.

### Ground items

- **Items lie on the ground** (`GroundItems`, in the engine): dropped from
  the inventory (its "Drop" option, packet 87), taken with "Take" (packet
  236), and left by fights. A dropped item is its owner's alone for 60
  seconds, then everyone's, and disappears 3 minutes after the drop. A
  stackable item dropped where its owner already has a private pile of it
  joins the pile, which starts its timers again. World items (everyone's,
  coming back a while after they are taken) are supported for content to
  place; none are placed yet.
- **Taking an item** walks the player to it as the client does, and takes
  it on the tick they arrive: from its tile, or from next to it if it lies
  where no one can stand (a table). If they stop short, or someone else
  takes it first, nothing happens. Which pile is taken is decided on
  arrival: the player's own first.
- **No item is ever made or lost.** Everything happens on the game thread,
  in order. A drop checks for room before the item leaves the inventory;
  a pickup puts the item in the inventory first and takes off the ground
  exactly what went in, the rest staying there; an item is marked gone the
  moment it is, so a second pickup in the same tick finds nothing. A tile
  holds at most 128 items and a region 1024: a drop where there is no room
  keeps the item in the inventory, with a message.
- **Arrows, bolts and thrown weapons land under the target** with their
  hit, the shooter's to pick up, unless they break (one in five). A
  shooter's arrows on a tile make one pile.
- **Clients are told exactly what they can see.** Items live in the 8 by 8
  regions the client's zone packets address. Every change is recorded once
  a tick, with who can see it, and after each player's update each player
  is sent the changes in the 13 by 13 regions of their map: one packet per
  region, read back byte for byte by the tests as the client reads it. The
  client keeps its items when its map moves or its player changes plane,
  so then the player's regions that have ever held an item are cleared and
  sent afresh, which also puts right anything a client got wrong. Where a
  player sees two piles of one item on a tile and one goes, both are taken
  off and the other put back, since the client takes off the first with
  the id. An amount past 65,535 shows as 65,535 (the client's limit).
- `::grounditems` (admins) counts the items on the ground and on the tile.

### Magic combat

- **A new `magic` plugin** for the Magic skill: runes, the modern and
  Ancient spellbooks and their 48 combat spells, what casting needs, and
  the Ancient altar. Combat depends on it, as on prayer.
- **Casting a spell on a player** from the spellbook (the client's spell on
  player packet, 249, now decoded): the caster walks into reach (10 tiles,
  in sight), casts once when their attack timer allows, and stops, as in the
  game. Cast while autocasting, the fight goes on with the autocast spell.
- **Every combat spell**: the strikes, bolts, blasts and waves; Confuse to
  Stun; Bind, Snare and Entangle; Crumble Undead (never on players), Iban
  Blast, Magic Dart, the three god spells and Tele Block; the rushes,
  bursts, blitzes and barrages of smoke, shadow, blood and ice; and Charge.
- **The client's own requirements**: each spell's levels, runes and staff
  are read from the cache's spellbook, where the client checks them to
  light a spell up, and a test checks every one. Combination runes count for
  both their elements and elemental, battle, mystic, lava and mud staffs
  give endless runes, exactly as the client counts. Magic Dart needs 55
  Slayer, as its button says.
- **Accuracy and splashes**: the Magic level and magic attack bonus against
  70% of the target's Magic and 30% of its Defence, and its magic defence
  bonus. A miss splashes: no damage, no hit splat, no effect; the runes and
  the spell's experience are spent anyway, and the target still fights
  back.
- **Damage** up to each spell's max hit (Magic Dart's grows with the Magic
  level, chaos gauntlets add 3 to bolts, Charge and a god's cape raise a god
  spell to 30), cut by Protect from Magic. Spells give their own experience
  on casting, and 2 Magic experience per point of damage.
- **Timing**: every spell takes 5 ticks; missiles leave on the spell's
  release cycle and the hit lands when the missile arrives (2 to 4 ticks by
  distance). The impact graphic plays on the very cycle the missile
  arrives: it is sent on the tick before the hit, with a delay, so the
  target's own graphics in between cannot replace it.
- **Effects**: freezes (Bind 8 ticks to Ice Barrage 32, halved by Protect
  from Magic, with 5 ticks' immunity after), curses and shadow spells
  lowering a stat not already lowered, Claws of Guthix and Flames of Zamorak
  lowering Defence and Magic, Saradomin Strike draining prayer, blood spells
  healing the caster, and Tele Block (5 minutes, for teleports to come).
- **Autocasting** from the staff tab: "Choose Spell" opens the modern, the
  Slayer's staff's or (with the Ancient staff) the Ancient menu of the 377
  cache, and the "Attack with" box and the stances work as one group, as
  the client draws them (config 108). A new weapon or spellbook forgets the
  spell.
- **Spellbooks**: the Ancient altar in the Jaldraocht Pyramid switches
  between them, and the book is saved. Admins can use `::spellbook`.

### Engine

- **Holding a character still** (`Character#holdMovement`): freezes and
  stuns now hold a character in the walking queue itself, which drops its
  steps, from the client or the server, and reports it staying where it is.
  Stuns no longer need a task each to clear the queue every tick.
- `WalkingQueue#stopAfterNextMove`: a spell cast on arrival stops the
  caster there.
- `Inventory#getAmount` and `Inventory#take`, which count and take an item
  without reading the inventory into a plugin, or needing its definition.
- `Prayer::Altars.use`: another plugin can say what praying at an altar
  does.
- The zone packets the client reads for ground items: region updates (60,
  adding, removing and changing the amount of items) and region clears
  (64); and `ItemOptionEvent` and `PickupItemEvent` for what it sends.
- `ItemDefinition.isStackable(id)`, safe for an id with no definition.
- Services can be stopped, in the order `data/services.xml` lists them, and
  are started in that order too (it was a hash map's).
- `World#getPlayer(name)`; players online are found by name in a map.
- `Region#getObject(id, position)`.

### Fixes: what clients can send

- **Any tile could be a bank booth, a rock or an altar** to a client that
  said so. Objects must now be on the map where the client says, on the
  player's plane (`ObjectActionVerificationHandler`, the first handler of
  object clicks).
- **"Deposit X" of a negative amount made coins** out of one. Negative
  amounts do nothing, in the bank and in `Inventory#remove`.
- **Worn items could be dragged into any slot**, a shield onto the head for
  one. The game has no such dragging, so it is ignored. The bank can only
  be rearranged while it is open.
- Commands with several spaces, and empty ones, are read properly.
- One client's failing packet, however it fails, no longer ends the tick for
  everyone; a client sending faster than the server reads is logged once
  rather than for every packet, and cannot hold up the tick.

### Fixes: the rest of the audit

- **Stats recovered twice as fast, and Prayer points came back by
  themselves.** Apollo's own recovery task still ran beside the combat
  plugin's. It is gone; only altars restore Prayer.
- **Players going west or south never left the view** of those they left
  behind, whose clients went on drawing them, because the distance between
  two positions was not absolute. Players on other floors are not shown
  either.
- **Objects on bridges** (760 with options, four bank booths among them) are
  on the plane of whoever crosses the bridge, as in the client.
- **Three ore rocks had wrong ids**, one of them a catapult's, so some clay
  and tin rocks could not be mined.
- **Levels came one point of experience early** with fractions of a point.
  The table is worked out once, not at every hit. A new combat level shows
  at once.
- **An idle client's connection to the update server was closed** by the
  message it sends to keep it open. A file the cache does not have (16 of its
  music tracks) is answered as missing instead of not at all. Requests of the
  same priority are served in order, and there is room for a full server to
  load at once.
- Depositing noted items into a full bank that has the item works. Wielding
  or removing a stack that does not all fit keeps the rest.
- Walking to an object and stopping short of it ends the action, which used
  to wait for ever.
- A window or an amount dialog opened by another one's listener is no longer
  forgotten.
- A failure while sending players their updates is logged; it was swallowed.
  A failing task is stopped even if it fails with an `Error`.
- Values in XML files may contain entities such as `&amp;`; all but the last
  part was lost.
- The low memory and reconnecting flags of a login were the wrong way round.

### Fixes: ground items and magic

- **A stack could be destroyed or made negative.** `Inventory#add` summed a
  stack and the amount added as ints, which wrapped round past
  2,147,483,647 into a negative amount (an exception, after a deposit had
  already taken the items from the inventory), and set a stack that
  overflowed to the excess instead of the most. A stack now fills to the
  most and the rest comes back.
- **A deposit onto a full bank stack lost what did not fit**; it now stays
  in the inventory. A deposit from an empty slot no longer throws.
- **Burying bones never worked from the client.** "Bury" is an item's own
  first option, which the client sends as packet 122; Apollo did not
  decode it, and the prayer plugin listened for an interface's item action
  instead. The item option packets (122, 16, 75 and 87) are now decoded as
  `ItemOptionEvent`s.
- **Plugins load after the plugins they depend on.** Apollo's plugin manager
  recursed on the plugin itself instead of each dependency, so dependencies
  were never loaded first and plugins loaded in whatever order a hash map
  gave: a plugin only worked if it used its dependencies once the game ran,
  never as its scripts loaded. Plugins now load after their dependencies,
  and by id otherwise, the same on every machine; a missing dependency or a
  cycle stops the server with the reason. A plugin's scripts are closed once
  read.
- **172 items had no name**, every rune among them. The item definition
  parser did not know code 113 and read code 114 as a short (the client
  reads a byte for each), so for any item with lighting values it read the
  rest of the definition wrongly, the name included. Every item of the 317
  cache that is not a note now has its name.

### Tests

- 45 more, 264 in all, that now cover what had none: logging in and out,
  saving, the update server, the handlers of clicks, and the server as a
  whole, with every plugin as it is installed.

### Under load

- The whole tick with 2000 players walking about takes 9 ms spread over 36
  map squares and 21 ms crowded into one, of the 600 ms there are. Saving
  all 2000 with full banks holds up one tick by 16 to 37 ms, and they are
  on the disk 7 seconds later.
- Ground items: one queue of timers by tick (no task per item), changes
  looked up by map square, and only the regions round a player read when
  they need everything. Measured with 87,000 items and 2000 players packed
  into 64 map squares: the timers take 0.05 ms a tick, 400 drops 0.24 ms,
  and sending every player the changes they see about 8 ms on one thread
  (the synchronization phase spreads it over the processor's cores). A
  player whose map moves costs about 45 microseconds.
- Freezes and stuns cost no task. Runes are counted and taken in Java, a
  call for each kind of rune. 2000 players casting every 5 ticks take about
  6 to 8 ms a tick, and their spells landing about 3 to 4 ms.

## apollo-mod 1.0.5S — started

Ranged combat and the Prayer skill, chasing as the game does it, and a
maintenance sweep of the combat systems for what could break under load.

### Ranged combat

- **Bows, crossbows and thrown weapons fight.** Shortbows and longbows of
  every wood, the crystal bow, ogre bows, Seercull, crossbows, Karil's
  crossbow, darts, knives, thrownaxes, javelins and the Toktz-xil-ul, each
  with its speed, range and animation.
- **Ammo**: a bow fires arrows up to its wood's tier (bronze and iron from a
  plain bow up to rune from yew and magic), crossbows fire bolts, Karil's
  bolt racks, ogre bows ogre arrows, the crystal bow its own. Each shot uses
  one up; thrown weapons throw themselves. "There is no ammo left in your
  quiver." and "You can't use that ammo with your bow." as in the game.
- **Reach is range and line of sight**: within the weapon's range (2 more on
  longrange, 10 at most) with nothing that blocks projectiles between, as
  the game traces it (`CollisionMap#hasLineOfSight`). Fences stop walking but
  not arrows; walls stop both.
- **Projectiles**: the draw graphic, then the arrow, bolt or thrown weapon
  flying to the target and following it (a new zone packet, encoded from the
  client's reader). Graphics are matched to each metal by their colours in
  the cache.
- **Hits land when the projectile does**, on the first tick after it
  arrives: 2 ticks for an arrow up to 3 tiles away, 3 up to 9, 4 beyond.
  Damage and protection are settled when the shot is fired. Hits in flight
  wait in one queue that one task lands each tick, before anyone acts.
- **Accuracy and max hit** use the Ranged level, the ranged attack bonus and
  the ammo's ranged strength. Accurate (+3 Ranged), rapid (a tick faster)
  and longrange (+3 Defence, +2 range) work as in the game; ranged Accurate
  is now its own attack style, so it trains Ranged, not Attack.
- **Specials**: the magic shortbow's Snapshot (two arrows), the magic
  longbow's Powershot (always hits) and the Seercull's Soulshot (lowers the
  target's Magic by the damage dealt).

### Chasing

- **Chasing works as in the game, getting stuck included.** Clicking Attack
  walks the client's path to the target, round anything in the way. Once the
  target moves, the attacker follows it straight, a step at a time, and an
  obstacle between them stops it, until the target comes back into the open
  or the player clicks Attack again, which searches afresh. A target that
  cannot be reached at all ends the fight with "I can't reach that!".

### Prayer

- **A new `prayer` plugin** for the Prayer skill, which combat depends on.
- **All 18 prayers** of the prayer tab: switching on and off (with the level
  needed and the points), groups that replace each other, and the game's
  drain (60 plus 2 per point of prayer bonus).
- **What they do**: the Attack, Strength and Defence prayers raise the
  levels the combat formulas use; the protection prayers cut another
  player's hits by 40% and show their head icons; Rapid Restore and Rapid
  Heal double recovery; Smite drains a quarter of the damage dealt from the
  victim's prayer; Redemption heals a quarter of the Prayer level when a hit
  leaves its player under a tenth of their Hitpoints; Retribution hits a
  killer standing next to its player. Every prayer goes out on death.
- **Burying bones** for experience, and **praying at any altar** ("Pray-at")
  to refill Prayer points.
- **Head icons**: `Player#setPrayerIcon`, encoded as the client's head icon
  bits.

### Client ids

- Every animation and graphic the combat and prayer plugins send is checked
  against the cache the client runs (`TestClientIds`): the client looks them
  up by id without checking, so an unknown one breaks it.

### Under load and robustness

- **An arrow fired or a dart thrown sends no appearance update**: the
  appearance only changes when the item in a slot does, not its amount, so a
  shot no longer sends the shooter's whole appearance to everyone around.
  The combat tab and equipment bonuses likewise ignore amount-only changes.
- **Prayers cost a lookup**: the drain, boosts and protection of each set of
  prayers are worked out once. With 2000 players praying, the drain takes
  about 3 ms a tick; 2000 ranged attacks in one tick about 25 ms.
- **One failure no longer stops a whole system.** Hits in flight, the prayer
  drain and recovery each run as one task for every player, and the
  scheduler stops a task that raises for good: one bad hit would have
  stopped every hit in flight on the server. Each player's part is now
  guarded and a failure is logged (`Combat.safely`).
- **A search that finds no way is remembered** for 3 ticks: it explores
  everything in reach (about 0.1 ms), so a client clicking Attack on an
  unreachable target every tick now costs one search, not one a tick.
- **Hits in flight at a character are forgotten when it respawns**, so a hit
  from before its death cannot land on its new life (flights are
  shorter than dying, but nothing made sure of it).
- **A character already dying is not killed again** (two blows landing
  together, or Retribution answering Retribution).
- **Redemption needs a hit that deals damage**, not a 0 landing on a player
  who was already low.

### Fixes

- **Withdraw-1 and Deposit-1 work again**, as do bank booths and rocks. The
  prayer plugin handled the first item and object options as their own
  events, and an event goes only to the chain of its most specific class
  that has one, so those clicks never reached the bank. Plugins now handle
  `:item_action` and `:object_action` and check the option;
  `TestPluginEvents` keeps it so.
- **Retribution, Smite and Redemption show their head icons.** The client
  drew a player's head icon bits from the table hint arrows and the
  multi-combat icon share, which does not hold those three (on spare bits,
  Smite showed the crossed swords and Redemption the hint arrow). The client
  now gives players their own table with them on bits 6, 1 and 2, and the
  server sends those bits.

## apollo-mod 1.0.4U — unfinished

Maintenance ahead of 1.0.4F: PID swaps, a scheduler timing fix, and work
done once instead of every tick, measured against 2000 players online. Every
packet was checked against the 317 and 377 client sources, and the
documentation against the code.

### PID

- **Players are processed in PID order.** Each tick, players' packets are
  handled and their actions (fights, skills) run in a fixed order, so when
  two players attack each other on the same tick the one with the lower PID
  hits first, and wins if the hit kills. Other scheduled tasks run before
  players' actions, in the order they were scheduled.
- **PID swaps.** The order is shuffled every 100 to 150 ticks (60 to 90
  seconds, at random), and a player logging in takes a random place, so
  nobody keeps the advantage. See `org.apollo.game.model.PidOrder`. PIDs are
  separate from player indices, which clients use and which do not change.

### Timing

- **A task with a delay of n now runs every n ticks, not every n + 1** (an
  Apollo bug). Fights checked in every other tick, so weapons with an odd
  speed attacked a tick late (speed 5 every 6 ticks, 7 every 8); a death
  took about twice its 5 ticks; stuns let a tick of movement through; special
  energy came back every 51 ticks. Skilling actions such as mining are a
  tick faster too, as their delays always intended.

### Map and collision

- **The map is loaded from the cache** as the client builds its scene: the
  map index, every map square's terrain (heights, overlays, underlays and
  tile settings) and objects, and the object definitions, decoded as the
  client decodes them (an unknown object definition code is an error, not
  skipped). The 377 cache's 660 map squares and 1,376,518 objects load in
  about half a second at start-up and keep about 27 MB.
- **Collision is the client's**: walls, solid objects and roofs, blocked
  tiles and interactive ground decoration are flagged with the client's
  flags and rules, including bridges (what the cache puts over a bridge
  belongs to the plane below), and steps are allowed exactly when the
  client's pathfinder would take them. Tiles with no map data are blocked.
  See `org.apollo.game.model.region`.
- **Walking is checked.** Every step a client sends (and every step the
  server adds) is checked; a path stops at the first step the client's own
  pathfinder would never take, so a forged or stale path cannot walk
  through walls.
- **The client's pathfinder, on the server** (`PathFinder`): the same
  search in the same order, so a path found on the server is the path the
  client walks. Each search costs only the tiles it explores.
- **Combat uses it.** Fighters chase along the path the client walks to a
  player (searched again only when the target moves), melee does not reach
  through walls, a fighter on the target's tile steps off it, an unreachable
  target gets "I can't reach that!", and Shove cannot push into walls.
- The original Apollo's empty classes are filled in: `Region` (8 by 8 tiles, with collision flags
  per plane and objects packed one `int` each), `RegionRepository`,
  `StaticObject` and `StaticObjectDefinition`.

### Combat

- **Players attack on the tick they arrive.** Movement comes after the fight
  in a tick, so the reach was checked before the attacker's step and the
  first attack after an approach came a tick late (on top of the every
  other tick of the scheduler bug above). The fight now checks reach from
  where the step will land, as RuneScape does, and a target whose PID comes
  first is seen where it has stepped. The weapon's delay was never the
  cause: it only counts after an attack.
- **Spears use the spear animations**: 2080 lunge, 2081 swipe and 2082 pound
  (the cache's set for Guthan's warspear, which now uses one per stance
  too), instead of a sword's slash and a mace's pound.
- **Slashes use animation 390 instead of 451**: the same frames, but masked,
  so the legs keep walking. The client holds a player still for a full-body
  animation, which showed on attacks made on arrival. Every melee attack and
  block animation is now masked.
- `Player#send` queues events until the player has a session, instead of
  throwing for a player in the world without one.

### Commands

- **`::interface [id]`** opens an interface by id in the main window, for any
  player (plugin `cmd-interface`). The client does not check the id: one
  that is not an interface disconnects the player who typed it.

### Performance

- **Equipment bonuses are worked out when the equipment changes**, not on
  every attack: they are cached against the equipment's modification count
  (`Inventory#getModificationCount`).
- **The equipment tab's bonus lines are only sent when they change**: none
  when nothing did, and only the changed lines when it did, instead of all
  twelve on every equipment change.
- **Recovery is spread over every tick.** Each player still recovers every 50
  (special energy) and 100 (stats) ticks, but at a time set by their index,
  so with 2000 players online a tick handles about 60 instead of a tick every
  minute handling all 2000.
- A fighter's weapon is looked up without reading its name each tick, and
  whether a shield blocks like one is worked out once per item.

### Packets

- **Six decoders read a field with the wrong byte transformation**, all from
  the original Apollo; each now reads what the client writes, and
  `TestDecoders` checks them against packets built as the clients build them:
  - 317 chat (4): the text colour and effects (as `128 - value`), so coloured
    and animated chat came out wrong.
  - 317 moving an item (214): the slot it is dropped on.
  - 317 item options 2, 3 and 5 (117, 43, 135; the bank's Withdraw 5, 10 and
    X): the slot, the interface and the slot respectively, which came out
    off by 128.
  - 377 third object option (50): the object id and x were swapped.
- **Three packet lengths were wrong**, so the packet would have scrambled
  every packet after it on that connection: the 317 client's item on an NPC
  (57) and name entry (60) are 8 bytes, not 0 (neither can be sent yet: there
  are no NPCs or name prompts), and the 377 client's private message (227) is
  variable-length, not 9 bytes.
- Every other 317 and 377 decoder and encoder, the player update blocks and
  the packet lengths match the clients and 2006Scape's 317 server.

### Documentation

- Working notes and reference sources are no longer part of the repository.
- The READMEs and this changelog describe running, the new item data and the
  packet fixes.

## apollo-mod 1.0.4S — started

Melee combat with its interfaces, special attacks and real equipment bonuses,
and the fixes found on the way. Interface, button and config ids come from
the 377 cache and are checked against it by the tests.

### Melee combat

- **The combat tab follows the weapon.** Each weapon class (unarmed, dagger,
  sword, scimitar, longsword, mace, warhammer, axe, battleaxe, 2h sword,
  spear, halberd, pickaxe, whip, claws, staff, scythe, and the bow, crossbow
  and thrown tabs for 1.0.5S) shows its own tab, with the weapon's name and
  model. Wielding, removing or swapping a weapon switches it.
- **The attack style buttons work.** Each button is a stance with its own
  attack type, attack style and animation, so a scimitar's Lunge stabs and a
  mace's Spike stabs. The chosen button carries to the next weapon, clamped to
  the buttons it has, as in the game. `::style` still works and now takes the
  button's name (`::style lunge`).
- **Special attacks.** The bar shows for weapons with a special and fills from
  the energy config; clicking it switches the special on. Specials: dragon
  dagger (Puncture, two hits), dragon longsword (Cleave), dragon mace
  (Shatter), dragon scimitar (Sever), dragon halberd (Sweep), abyssal whip
  (Energy Drain), granite maul (Quick Smash, at once, without waiting for the
  weapon), dragon spear (Shove: pushes the target a tile and stuns it), dragon
  battleaxe (Rampage) and Excalibur (Sanctity). Energy comes back 10% every 30
  seconds and refills on death. The effects that need prayers or run energy
  (Sever, Energy Drain) only have their accuracy bonus in this step.
- **Real equipment bonuses.** `data/item-bonuses.txt` holds the game's own stats
  for 914 items, replacing the estimates from item names, and the equipment tab
  shows them in place of the "+120" placeholders.
- **Auto retaliate** follows the button on the player controls tab.
- **Recovery.** Every minute Hitpoints heal by one and boosted or drained
  stats move one level back to normal, so Rampage's boost wears off.
- **Saved with the player:** the chosen style, auto retaliate and special
  energy, so relogging no longer refills the bar. This is a new optional
  section at the end of the save file: older saves load as before, and
  plugins choose what is saved with `SavedAttributes.register`.
- Weapon speeds, attack and block animations follow the weapon (a shield
  blocks with its own animation), including the Barrows and TzHaar weapons.
- Ranged weapons show their tab but cannot attack until ranged combat in
  1.0.5S.

### Running

- **Run energy and the run button.** The Walk and Run buttons on the player
  controls tab work, and so does ctrl-clicking a path to run it. Running
  moves two tiles a tick and costs 0.67% energy a tick, up to 1.34% when
  carrying 64 kg or more; not running gives back 0.08% a tick, plus 0.01% for
  every 6 Agility levels. When the energy runs out the button switches
  itself off. The tab shows the energy and the weight carried. Both the
  energy and the button are saved; dying and `::heal` refill the energy.
- **Item weights.** `data/item-weights.txt` holds the weights of 4,139 items
  (from osrsbox-db, GPL-3.0, kept only where its ids name the same item as
  the 377 cache). Worn items count, notes do not, a stack counts once, and
  boots of lightness weigh -4.5 kg when worn.
- **Weapons change how players stand, walk and run.** A whip, 2h sword,
  staff, halberd, granite maul and the Barrows weapons have their own stand,
  walk and run animations, which every player sees.

### Melee changes

- **The dragon dagger** stabs and lunges with animation 402 and slashes with
  390, instead of the plain dagger's 412 and 451.
- **The abyssal whip's special** uses 50% energy and hits either the maximum
  hit or 0, each half the time, whatever the accuracy.
- **The dragon scimitar's special** is 10% more accurate and rolls its
  accuracy twice, keeping the better roll. Its victim stops running and
  cannot run for 17 ticks (10.2 seconds): the run button switches off and is
  set back to walk if clicked, and ctrl-clicked paths are walked.
- The obsidian shield (TokTz-Ket-Xil) blocks with the shield animation.

### Engine

- New client events for the 317 protocol: `ConfigEvent` (packets 36 and 87),
  `SetInterfaceHiddenEvent` (171), `SetInterfaceItemModelEvent` (246), and a
  317 encoder for `SetInterfaceTextEvent` (126). The 377 protocol does not
  encode them yet.
- `Character#forceChat`, the forced chat update block (mask 0x4), for shouts.
- `UpdateRunEnergyEvent` (packet 110) and `UpdateWeightEvent` (240) for the
  317 protocol, `RunEnergy`, `MovementAnimations` in the appearance block
  (both protocols), and a walking queue that asks the character whether it
  may run.
- **The walking queue reconnects client and server paths properly.** Apollo
  compared an old step's x with the player's y when the two disagreed, so
  the fallback rarely worked.
- **Wielding a two-handed weapon without a shield** no longer throws in the
  equip handler (an Apollo bug the granite maul exposed: the weapon was
  wielded, but the error was logged and the handler cut short).
- **Weapons that could not be wielded can be.** `equipment-377.dat` had no
  slot for every warhammer, claws, Excalibur, Silverlight, the degraded
  Barrows weapons, poisoned darts, javelins and knives, and a few more. The
  equipment updater now knows their names, two-handedness and level
  requirements; the regenerated file adds 154 items and changes no others.

### Fixes

- **Equipment no longer duplicates.** Adding a non-stackable item to an
  inventory always reported a leftover, even when everything fitted. Removing
  a worn item therefore put it in the inventory, decided it had not fitted,
  showed "Not enough inventory space" and put it back on: one copy in each.
  `Inventory.add` now returns null when everything fits, as documented, and no
  longer switches events back on when a caller has paused them. Its other
  callers (mining, the bank, `::item`) behave as before.
- **Combat level is calculated correctly.** The formula used 0.235 and an
  extra 1 instead of a quarter, and rounded part-way through: mid-level
  players were a level low, and maxed players showed 123 instead of 126. The
  skills tab's "Combat Lvl" line shows this value, so it is now right too.
- **Cache archives compressed as a whole decode.** Their entries came back as
  zeros; the interface archive is one of them.
- **`org.apollo.tools.InterfaceDumper`** lists a cache's interface components
  (text, options, scripts and the config values they react to, layout and
  hidden layers), which is where the combat tab ids came from.
- **Overhead chat over the health bar** is how the 317 client draws them: both
  are anchored to the model's height, with the bar only slightly higher. The
  server only sends the text, so the fix belongs in the client: lift the chat
  while the health bar shows.

## apollo-mod 1.0.3F — review and cleanup

A review of everything changed since the original Apollo, for unintended
differences in threading, performance or gameplay, and a cleanup of the combat
plugin ahead of 1.0.4S and 1.0.5S.

### Threading and performance

- Logging in no longer blocks a network thread. Registering a player waits
  for the game lock, which is held for the whole pulse; since the Netty 4
  update that wait happened on a Netty event loop, stalling every connection
  on it while a pulse ran. It happens on the login worker again, as in the
  original Apollo.
- The Ruby plugin runtime is back to JRuby's default (singleton) scope, as in
  the original Apollo.
- Audited every other change against the original. No other change alters the pulse, its order or the
  threads that touch game state.

### Combat plugin

- Split into files by responsibility: `state.rb`, `styles.rb`, `rules.rb` and
  `melee.rb` are new; see `data/plugins/combat/README.md`.
- Attack styles are one record each (boosts and trained skills together),
  where they were split between two files.
- Items have a full bonus vector (stab, slash, crush, magic, ranged, the five
  defences, strength and more), from a swappable source, so real item data can
  replace the name-based estimates without touching the rest.
- Weapons have an attack type, and attacks are checked against the matching
  defence.
- Melee is a combat style module behind a small interface, which ranged and
  magic can implement.
- Hit resolution (damage, block animation, experience, retaliation, death) is
  shared by every combat style.
- Gameplay is unchanged: the same rolls, timings, rules and messages.
- Attack styles are keyed by string, not symbol. Under sustained load, a
  `fetch(:accurate)` on a hash containing `:accurate` intermittently failed
  (with the JIT on or off); creating the symbol at run time was the common
  factor, and the failures stopped once it was removed.

### Naming and versioning

- `SetPlayerActionEvent` calls its 1–5 value `option`, like
  `PlayerActionEvent`; the combat constant is `Combat::ATTACK_OPTION`.
- The build is `apollo-mod` 1.0.3F: the server logs its version at start-up,
  and the archive is `apollo-mod-1.0.3F-dist.tar.gz`.

## Roadmap

- **1.0.3F:** review and cleanup (done).
- **1.0.4S:** complete melee: combat-tab interfaces, special attacks, correct
  equipment bonuses, running (done).
- **1.0.4U:** the map and collision, processing order and timing (done).
- **1.0.5S:** ranged combat and prayer (done).
- **1.0.5U:** magic combat and ground items (done).
- **1.0.5F:** skulling, and drop on death (done).
- **1.0.6S:** poison, multi-way combat, and the rest of magic (done).
