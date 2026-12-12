# Implementation notes

How the [spec](SPEC.md) is implemented, and decisions taken along the way that the spec did not fix.
Decisions taken by Claude without explicit instructions are marked as such until the user approves them.

## Increment 1 — summon core

### Last known location
- Stored per entity UUID in world data (`familiarsongs_tracked_entities`), together with the entity type and custom name (added in increment 2, for the book).
- Updated when the entity loads, when it is saved away (chunk unload, or riding a player who logs out), every 5 s while loaded, and after each summon.

### Summoning an unloaded entity
- A temporary chunk ticket is added at the last known chunk. The summon completes on a later tick, when the entity appears. The ticket is always released.
- `NOT_FOUND`: the chunk's entities loaded and the entity is not among them.
- `TIMEOUT`: the chunk did not load in time (`chunkLoadTimeoutSeconds`, default 10 s).
- The timeout is measured in **real time, not ticks**. With `/tick sprint` (and on the game test server) ticks run much faster than 50 ms, and a tick-based timeout expired before the chunk could load.
- After a same-dimension move, the entity's tracking is restarted (`ServerChunkCache#removeEntity` + `addEntity`). Vanilla spawns an entity on a client at the last position it sent for it, which is only updated while the entity is in entity-ticking range. An entity moved from a chunk loaded by our ticket (or any non-entity-ticking chunk) appeared at its old position on the client and stayed there: heard but not seen until reload (found in manual testing, v0.4.0). Restarting the tracking sends it from scratch at its new position. The unloaded-chunk game test checks the position vanilla would send.

### Spot search
- Candidate blocks within a sphere of `searchRadius`, closest first.
- A spot is valid when the entity's box:
  - does not collide with blocks;
  - does not overlap the player;
  - is **visible from the player**: no block with collision between the player's eyes and the center of the box.
- Visibility uses collision shapes: glass blocks it; grass and flowers do not.
- Optional solid ground below the spot (`requireSolidGround`, default off).
- Fluids, lava and whether the player is flying or swimming are not checked (spec §7.2).

### Leash
- The leash is broken with vanilla's `dropLeash(…, dropItem = true)`. The mod never hardcodes the lead item, so mods that change what a leash drops keep working.
- **Same dimension**: the leash is broken right after the move, in the same tick, so the item drops **next to the player**.
- **Another dimension**: vanilla breaks the leash *without* dropping the item when an entity changes dimension. So the mod breaks it **before** the move, and the item drops **where the entity was**. Agreed with the user.

### Cross-dimension (disabled by default)
- Uses vanilla teleport. Vanilla moves an entity between dimensions by creating a new Java object with the same UUID and data, and removing the old one.
- It is still the same entity (same UUID, never duplicated), but technically the copy is made by vanilla, not by the mod.

### Entity riding a player who logs out
- Vanilla stores the entity (`UNLOADED_WITH_PLAYER`) inside that player's data.
- While that player is offline, the entity does not exist in the world, so the summon gives `NOT_FOUND`.

### Debug commands (op level 2)
`/familiarsongs debug track <entity>`, `untrack <uuid>`, `list`, `summon <uuid> [player]`.

## Increment 2 — links and rules

### Modules
- `link.Note` / `link.Melody`: the five notes and note sequences.
- `link.Note` order is part of the saved data (melodies are saved as the characters of `Note#digit()`, derived from the enum order). New notes may only be appended.
- `link.LinkStore`: data only (links per player in creation order, an entity → player index). World data `familiarsongs_links`.
- `link.LinkService`: every rule. It keeps `LinkStore` and `TrackedEntityStore` in sync: linking starts tracking the entity, unlinking stops it.
- `notice.Notices` / `notice.NoticeStore`: generic chat messages for a player, sent at once if online or queued until their next login. World data `familiarsongs_notices`. Not specific to links.
- `command`: `FsCommands` builds `/familiarsongs debug`; `TrackingCommands` and `LinkCommands` add each module's subcommands.
- `summon.SummonCheck`: a check that runs on the loaded entity right before it is moved. `LinkService` uses it for ownership, so `SummonService` still knows nothing about links.
- `summon.SummonResult` is `Success` or `Failure(SummonFailure reason)`. A `SummonCheck` returns an optional `SummonFailure`, so by its type it cannot report a success.

### Rules
- **Linkable**: any entity implementing vanilla `OwnableEntity` whose owner UUID is the player's. Entities without an owner give `NOT_LINKABLE`; owned by someone else, `NOT_YOUR_PET`.
- **Limit**: checked before the melody (spec: "rejected before the minigame"). So when the player is full, a melody that would replace another link is rejected too.
- **Melody length**: only the current configured length can be created. Links made with another length stay playable.
- **Server never trusts earlier checks**: `link()` checks every rule again, even if `canLink()`/`checkMelody()` were called before.
- **Owner change**:
  - At summon time: the summon fails (`NOT_OWNER`) and the link is removed (spec §13).
  - If the new owner links an entity still linked by the old owner, the old owner's link is removed. The old owner is not notified.
- **Death**: the link is removed and the entity is no longer tracked.
  - Online owner: told at once.
  - Offline owner: told at next login (queued in world data).
  - The notice goes to **chat**, not the action bar, so it is not missed (an action bar message lasts a few seconds, and at login the player may not be looking).
- **Entity removed without dying** (discarded by a command or another mod, `DISCARDED`): the link is **kept**; the summon will give `NOT_FOUND`. Same as a stale location (spec §13): removing the link could lose data if a mod removes and re-adds the same entity.
- **Entity held outside the world** (`summon.EntityHolderCheck`): an entity that exists but is stored inside something else gives `UNAVAILABLE` ("cannot be summoned right now").
  - Vanilla case: a parrot on an online player's shoulder (`ShoulderHolderCheck`).
  - Other mods' mechanics (e.g. a pet stored in an item) can be supported by registering a check with `SummonService.addHolderCheck`.
  - Offline players' data is not read: a parrot on an offline player's shoulder, or an entity ridden by a player who logged out, gives `NOT_FOUND`.

### Config ranges
- `maxLinks`: 1–64 (default 4).
- `melodyLength`: 1–16 (default 6).

### Debug commands (op level 2)
- Melodies are written with one character per note (`Note#digit()`): 1 = D5, 2 = F5, 3 = A5, 4 = B5, 5 = D6. The error message for an invalid melody lists them, generated from `Note`.
- `/familiarsongs debug link <entity> <melody> [replace]`, `unlink <melody>`, `links`, `play <melody>`.
- `play` summons only on an exact match; the delay/prefix logic belongs to the minigame (increment 3).

### Not covered by automated tests
- Delivery of queued notices at login. The queue itself is tested, but a mock player cannot log out and back in with the same UUID.

## Increment 3 — summon minigame

### Modules
- `item.OcarinaItem` / `item.FsItems`: the placeholder ocarina (stack size 1, creative tab "Tools & Utilities", no recipe yet). `FsItems.register` receives the loader's registry as a callback, so the item is created in common code and registered at each loader's registration time.
- `minigame.MelodyMatcher`: pure decision for the notes played so far: `WAIT`, `MATCH`, `MATCH_AFTER_DELAY` (a longer melody starts with it) or `FAIL` (length limit reached).
- `minigame.SummonMinigame`: the server sessions (one per player): notes, delayed match, inactivity timeout, end on leave/death/Esc.
- `minigame.MinigameSounds`: every sound of the minigame in one place (note instrument, error and success jingles), so they are easy to change. `JinglePlayer` plays a jingle's tones on later ticks.
- `network`: four payloads. Client → server: `NotePlayedPayload`, `StopPlayingPayload` (Esc). Server → client: `OpenOcarinaPayload`, `CloseOcarinaPayload`.
- `platform.Services` / `platform.NetworkHelper`: sending payloads, implemented by each loader (found with `ServiceLoader`).
  `java.util.ServiceLoader` is the JDK's standard way to find implementations (`META-INF/services` files), and the MultiLoader-Template uses this same `Services` pattern. Chosen over having each loader entrypoint set a static field because the implementation is resolved on first use, so common code never sees it unset whatever the initialization order, and the field can be `final`. Cost: a missing or wrong services file only shows at runtime (it fails at once with an `IllegalStateException`).
- `client`: `OcarinaScreen`, `FsKeyMappings`, `OcarinaClient` (handlers of the server's payloads). Only used from client entry points and client payload handlers.

### Flow
1. Right-click (not sneaking): the server starts a session and sends `OpenOcarinaPayload`; the client opens the screen. The screen opens when the server confirms, not on the client's own click, so the client never shows a minigame the server did not start.
2. Each key press: the client draws the note and plays it at once (UI sound, not positional), then sends it. The server plays it for the other nearby players and runs `MelodyMatcher`.
3. The server ends the session and sends `CloseOcarinaPayload` on: match (summon), `FAIL`, inactivity timeout, ocarina no longer in either hand. On Esc the client closes and sends `StopPlayingPayload`. Leaving or dying ends it without a message.

### Details
- Summon: cooldown (vanilla item cooldown) is applied when a summon starts, not on `FAIL` or timeout. The result goes to the action bar, with the success jingle, or the error jingle on any failure (no room, not found, …).
- Inactivity timeout: the screen just closes, no sound.
- Screen: a five-line staff, one line per note (D5 bottom, D6 top), with each line labelled with its key; the last 16 notes are shown (may later depend on the configured melody length). It does not pause the game, so in singleplayer the delay and the summon go on. Key repeat is ignored (holding a key plays the note once); a note key bound to a mouse button works too. When the server ends the minigame while a note key is still held, the screen closes only once the keys are released: closing a screen marks every held key as pressed in the game (`KeyMapping.setAll()`, not on macOS), so a held Space made the player jump (found in manual testing).
- Jingles: error = bass notes at pitch 0.707 then 0.5 (4 ticks apart); success = chime at 1.0, 1.26, 1.498 (a major triad, 3 ticks apart).
- Sneak + right-click with no target does nothing yet (the book comes in increment 5).
- `NetworkHelper.sendToPlayer` drops a payload the client cannot receive (a client without the mod, or a game test's mock player). NeoForge refuses to send to such a connection; Fabric does not check. Dropping on both keeps them the same.

### Config
- `minigame.noteDelayMillis`: 1000, 0–5000 (milliseconds, finer than the spec's "1 s").
- `minigame.inactivityTimeoutSeconds`: 30, 5–600.
- `summon.cooldownTicks`: 20, 0–1200 (ticks, the unit of the vanilla item cooldown).

### Not covered by automated tests
- Everything on the client: the screen, key mappings, local note sound and the payload round trip. Game tests run on a dedicated server, which does prove that no client class is loaded on the server.

## Increment 4 — linking minigame

### Modules
- `item.OcarinaEntityUse`: sneak + right-click on an entity with the ocarina. Called by each loader's "player uses an entity" event (Fabric `UseEntityCallback`, NeoForge `PlayerInteractEvent.EntityInteract`), on both client and server, once per hand. Returning `SUCCESS` stops the entity's own action (spec §4).
- `minigame.LinkingMinigame`: the server sessions (one per player): first play, second play, retries, cancel and timeout.
- `minigame.Minigames`: routes the client's payloads and the server events to the minigame the player is playing. A player plays at most one minigame at a time.
  Known limitation: adding a minigame means adding it to every method of `Minigames`. Kept this way because no more minigames are planned; if one is added, the better shape is a common `Minigame` interface with `Minigames` iterating over a list of them.
- `minigame.MinigameUtils`: common methods used by both minigames (ocarina in hand, note for the other players, jingles, closing the screen).
- `network`: `OpenOcarinaPayload` now carries the screen title and the attempt length; new `OcarinaStatusPayload` (server → client: a message under the staff and optional guide notes).

### Flow
1. Sneak + right-click on a creature: the server checks `LinkService.canLink`. If the entity cannot be linked (no owner, someone else's, already linked, limit reached), the message goes to the action bar and nothing opens. Otherwise a session starts and the screen opens with the title "Linking <name>".
2. The player plays a melody of the configured length. The server then sends a status: "Play it again" with the prompt jingle, or, if the melody is already used by another link, a warning naming that entity, with the warning jingle (spec §13: warned right after the first play).
3. Second play: if it matches, the server links with `LinkService.link`, which checks every rule again. A replacement is confirmed only if the player was warned. If it does not match: error jingle, a "doesn't match" status, and the player tries again (spec §6). Retries are unlimited until the inactivity timeout; choosing another melody means closing and starting again.
4. The session ends like the summon one (Esc, leave, death, ocarina no longer in hand, inactivity). It is also cancelled, with an "out of reach" message, if the entity dies, unloads, changes dimension or gets more than 8 blocks from the player.

### Details
- The entity is held still each tick (path stopped, looking at the player). The vanilla `NoAI` flag is not used: it is saved with the entity, so a crash during the minigame could leave the pet frozen. External forces still move it (spec §6).
- An item in the main hand keeps its vanilla priority over an ocarina in the off-hand, because the loaders ask the main hand first. Consequence (checked in vanilla's `Wolf.mobInteract`): with an empty main hand, sneak + right-click on an owned wolf makes it sit, so an off-hand ocarina never links a wolf. Accepted: linking from the off-hand is not important; to revisit if players find it annoying.
- Only creatures (`Mob` or `OwnableEntity`) take the click: boats, minecarts, item frames and armor stands keep their own action.
- On the client, the hook takes the click for any creature; the server decides whether the entity can be linked and answers with a message.
- The staff clears itself when a new attempt starts (the first note after a full attempt), on the client, so a fast next note is never wiped out by a late server reply.
- Jingles (provisional, `MinigameSounds`): prompt = chime at 1.0 then 1.26 (3 ticks apart); warning = two "bit" notes at 0.84 (4 ticks apart).
- Messages after linking: "<name> is now linked", or "... <old name> has been unlinked" when replacing. The melody is not shown as text; the book will show it.

### Config
- `minigame.showFirstMelody`: false. If true, during the second play the first melody is shown greyed on the staff as a guide. Placed in `minigame` instead of a new `linking` section, next to the other minigame settings.
- The cancel distance (8 blocks) is fixed, not configurable.

### Not covered by automated tests
- The client (screen, status messages, guide notes, the loader hooks on the client side) and `showFirstMelody` (its effect is only visible on the client).
- The tests call `OcarinaEntityUse` directly, so the order in which each loader asks the hands is not tested.

## Multi-loader (v0.3.0)

### Layout
- `common`: all the mod's logic and assets, compiled against vanilla Minecraft only (Mojang mappings, through ModDevGradle's NeoForm mode). It cannot use Fabric or NeoForge classes.
- `fabric` / `neoforge`: only the entry point that registers the config and forwards the loader's events. The common sources are compiled into each loader's jar, so each jar is a complete mod: `familiar-songs-fabric-<version>.jar`, `familiar-songs-neoforge-<version>.jar`.
- Build conventions are in `buildSrc` (`multiloader-common`, `multiloader-loader`), based on the community MultiLoader-Template (branch 1.21.1), without its Parchment, Mixin and publishing parts (not used).
- No client code yet, so the Fabric client entry point (it was empty) and Fabric's split client/server source sets were removed. How client code is split will be decided with increment 3.

### Events
`ServerEvents` (common) is the only place that says what runs on each event and in which order. The loaders call it and do nothing else.
It is a fixed list on purpose: its only users are the mod's own modules, and the order matters (on each tick, `EntityTracker` runs before `SummonService`). An event bus inside `common` would move the same list to an init method and hide the order. To revisit if the list grows hard to read, or if other mods need events from us (those would be our own events, such as "entity summoned", added as an API).

| `ServerEvents` | Fabric | NeoForge |
|---|---|---|
| `onEntityLoad` | `ServerEntityEvents.ENTITY_LOAD` | `EntityJoinLevelEvent` (server side, not cancelled) |
| `onEntityUnload` | `ServerEntityEvents.ENTITY_UNLOAD` | `EntityLeaveLevelEvent` (server side) |
| `onServerTick` | `ServerTickEvents.END_SERVER_TICK` | `ServerTickEvent.Post` |
| `onServerStopping` | `ServerLifecycleEvents.SERVER_STOPPING` | `ServerStoppingEvent` |
| `onLivingDeath` | `ServerLivingEntityEvents.AFTER_DEATH` | `LivingDeathEvent`, lowest priority, not cancelled |
| `onPlayerJoin` | `ServerPlayConnectionEvents.JOIN` | `PlayerEvent.PlayerLoggedInEvent` |
| `registerCommands` | `CommandRegistrationCallback` | `RegisterCommandsEvent` |

`LivingDeathEvent` is fired before the death and can be cancelled by other mods; listening last and ignoring cancelled events makes it match Fabric's `AFTER_DEATH` (the entity really died).

### Config
- `FsConfig` (common) builds a `ModConfigSpec`. Fabric registers it through Forge Config API Port; NeoForge registers it natively (`ModContainer#registerConfig`). Both write `config/familiarsongs-server.toml`.
- `common` compiles against Forge Config API Port's `forgeconfigapiport-common-neoforgeapi` artifact (NeoForge's config classes without a loader). Its own maven (`maven.fuzs.net`) was not reachable from the development environment, so it is taken from the author's GitHub mirror (`raw.githubusercontent.com/Fuzss/modresources/main/maven/`), suggested by the user.
- That artifact's only class with Minecraft types (`TranslatableEnum`) uses Fabric's intermediary names, so `common` must not use it.

### Game tests
- The tests are in `common` and use only vanilla's game test API. They run on both loaders: `./gradlew :fabric:runGametest` and `./gradlew :neoforge:runGameTestServer` (each with its own world in `<loader>/build/gametest`).
- They use our own empty 8×8×8 structure, `familiarsongs_gametest:empty` (Fabric's `EMPTY_STRUCTURE` is Fabric-only).
- Fabric uses a test's `template` as the full structure name. NeoForge prefixes it (`minecraft:<class>.<template>`) unless the test has NeoForge-only annotations. So on NeoForge the tests are registered through a vanilla `@GameTestGenerator` in the NeoForge test mod (`FamiliarSongsGameTestsNeoForge`), which reads the same `@GameTest` methods and builds them the way Fabric does.
- New test classes must be added in two places: Fabric's test `fabric.mod.json` and `FamiliarSongsGameTestsNeoForge.TEST_CLASSES`.

## Design rules (all increments)
- **Never keep an `Entity` reference from one tick to the next: keep its UUID and look it up again** (`ServerLevel#getEntity(UUID)`, a map lookup). The Java object of an entity is replaced when it changes dimension (vanilla creates a new one with the same UUID), and a new one is created when its chunk unloads and loads again. A stored reference would point to an entity that is no longer in the world.
- For the same reason, `SummonResult.Success` carries no entity. Whoever needs the summoned entity (e.g. for a sound or particles) looks it up by UUID in the player's level.

## Testing notes (all increments)
- The game test world is reused between runs. Tests at fixed positions must not depend on what earlier runs left there.
- Tests that need chunks to be generated get a large timeout (6000 ticks). The test server runs ticks much faster than 50 ms, so a few hundred ticks can be less than a second.
- Mock players do not tick physics: client-reported state such as "on the ground" must be set by the test.
- Tests that wait for real-time delays (note delay, inactivity timeout) get a very large tick budget, since a few thousand ticks can pass in under a second.
