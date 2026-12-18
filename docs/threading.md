# Threads and timing

How work is split between threads in apollo-mod, and how that compares with
the original Apollo. Read this before adding anything that touches the world
from outside a plugin or the game thread.

## The threads

| Thread | Runs | Takes the game lock? |
|---|---|---|
| Game (one) | The 600 ms pulse: queued packets, scheduled tasks and plugins, then client synchronization | Yes, for the whole pulse |
| Synchronization pool | Building each player's update packet, in parallel, inside the pulse | No (the pulse holds it) |
| Netty event loops | Socket I/O, decoding packets, encoding and writing packets | **Never** |
| Login workers | Loading and saving players, registering a logged-in player | Yes, briefly, to register or unregister |
| Update workers | Serving cache files over on-demand, JAGGRAB and HTTP | No |

All game state (players, their skills, inventories and attributes, and all
Ruby plugin code) is only touched on the game thread, or under the game lock.
Plugins never need their own locking.

## A pulse

`GameService.pulse`, every 600 ms, holding the game lock:

1. Queue saves for players who logged out.
2. Handle each player's queued packets (event handler chains, plugins).
3. `World.pulse`: advance the tick; send newly logged-in players their
   initial packets and run `on :login` hooks; run scheduled tasks (actions,
   plugins).
4. Synchronize: move characters, then build and send every player's update.
5. Flush each player's connection once.

## What changed from the original Apollo

| Area | Original | apollo-mod | Effect |
|---|---|---|---|
| Network | Netty 3: writes encoded and queued on the calling thread | Netty 4: events encoded on the calling (game) thread, written by the event loop in order | Same ordering and encryption; no gameplay difference |
| Flushing | Each packet flushed as written | One flush per player per pulse, with `TCP_NODELAY` | Fewer system calls; packets reach clients at the end of the pulse instead of during it (a few ms) |
| Login | Login worker registers the player, writes the response and switches codecs | Login worker registers the player (as before); the response and codec switch are queued on the event loop while the lock is held | Same threads take the lock; the event loop never blocks |
| Initial packets | Sent while logging in, held until registered (with the player's index not yet set) | Sent by the game thread at the next pulse | Same arrival time; the client now gets its real index |
| Scheduler | A failing task ended the pulse, every pulse | A failing task is logged and stopped; the rest of the pulse runs | Only differs when something fails |
| New tasks | Queued in a non-thread-safe queue from several threads | A concurrent queue | Fixes rare corruption under concurrent logins |
| Plugins | JRuby singleton runtime | Unchanged | — |

Nothing else about timing changed: the pulse length, the order of its steps,
movement, synchronization and the parallel update building are as they were.

## Rules for new code

- Change game state only on the game thread (packet handlers, scheduled tasks,
  plugin hooks). From another thread, queue the work instead.
- Never take the game lock on a Netty event loop: it is held for the whole
  pulse, and every connection on that event loop would stall.
- In Ruby, avoid creating symbols at run time (`String#to_sym`) in code that
  runs every tick: key lookups by string instead. See CHANGELOG 1.0.3F.
