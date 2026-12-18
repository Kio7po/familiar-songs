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
- The caller can pass a waiting hook: it is called with the player when the wait starts, then every 40 ticks until the result, and never when the result is immediate. The debug commands pass none.
- The timeout is measured in **real time, not ticks**. With `/tick sprint` (and on the game test server) ticks run much faster than 50 ms, and a tick-based timeout expired before the chunk could load.
- After a same-dimension move, the entity's tracking is restarted (`ServerChunkCache#removeEntity` + `addEntity`). Vanilla spawns an entity on a client at the last position it sent for it, which is only updated while the entity is in entity-ticking range. An entity moved from a chunk loaded by our ticket (or any non-entity-ticking chunk) appeared at its old position on the client and stayed there: heard but not seen until reload (found in manual testing, v0.4.0). Restarting the tracking sends it from scratch at its new position. The unloaded-chunk game test checks the position vanilla would send.

### Spot search
- Candidate blocks within a sphere of `searchRadius` around the player, ordered by distance to the preferred spot: 3 blocks in front of the player (at most `searchRadius`), at the height of their feet, along the horizontal direction they face; ties prefer the player's height. When the spots in front are not valid (a wall), the valid spot closest to that point is used, to the side or behind.
- Spots on solid ground (the block below has a solid top face) come first, so that at a cliff edge the entity is not placed in the air in front of the player. Only when there is none within the radius is a spot in the air used (a player falling or flying). A spot over water counts as without ground.
- A spot is valid when the entity's box:
  - does not collide with blocks;
  - does not overlap the player;
  - is **visible from the player**: no block with collision between the player's eyes and the center of the box.
- Visibility uses collision shapes: glass blocks it; grass and flowers do not.
- `requireSolidGround` (default off) makes solid ground mandatory: without it, there is no spot in the air.
- Fluids, lava and whether the player is flying or swimming are not checked (spec §7.2).
- The entity is turned to face the player (body and head): teleporting sets only its rotation.
- Side effect, not intended: any spot on solid ground within the radius comes before a spot in the air, so a player falling or flying close to the ground gets the entity on the ground below instead of next to them. It is a consequence of preferring ground, accepted for now, not a goal; ideally the entity would arrive next to such a player.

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
- `item.OcarinaItem` / `item.FsItems`: the placeholder ocarina (stack size 1, creative tab "Tools & Utilities", recipes added in increment 6). `FsItems.register` receives the loader's registry as a callback, so the item is created in common code and registered at each loader's registration time.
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
- Screen: a five-line staff, one line per note (D5 bottom, D6 top), with each line labelled with its key; the last 16 notes are shown (may later depend on the configured melody length). It does not pause the game, so in singleplayer the delay and the summon go on. Key repeat is ignored (holding a key plays the note once); a note key bound to a mouse button works too. When the server ends the minigame, the screen closes after its animation (increment 7), once the note keys held at that moment have been released: closing a screen marks every held key as pressed in the game (`KeyMapping.setAll()`, not on macOS), so a held Space made the player jump (found in manual testing). A key released after the end and pressed again (to walk right after the animation) does not keep the screen open, and the game then gets it as held.
- Jingles: error = bass notes at pitch 0.707 then 0.5 (4 ticks apart); success = chime at 1.0, 1.26, 1.498 (a major triad, 3 ticks apart).
- Sneak + right-click with no target did nothing yet (the book came in increment 5).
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
- When an attempt is complete, its notes are drawn half transparent, like guide notes, until the next note starts a new attempt, so the end of each attempt is visible.
- The staff clears itself when a new attempt starts (the first note after a full attempt), on the client, so a fast next note is never wiped out by a late server reply.
- Jingles (provisional, `MinigameSounds`): prompt = chime at 1.0 then 1.26 (3 ticks apart); warning = two "bit" notes at 0.84 (4 ticks apart).
- Messages after linking: "<name> is now linked", or "... <old name> has been unlinked" when replacing. The melody is not shown as text; the book will show it.

### Config
- `minigame.showFirstMelody`: false. If true, during the second play the first melody is shown on the staff as a guide, half transparent. Placed in `minigame` instead of a new `linking` section, next to the other minigame settings.
- The cancel distance (8 blocks) is fixed, not configurable.

### Not covered by automated tests
- The client (screen, status messages, guide notes, the loader hooks on the client side) and `showFirstMelody` (its effect is only visible on the client).
- The tests call `OcarinaEntityUse` directly, so the order in which each loader asks the hands is not tested.

## Increment 5 — music sheet book

### Modules
- `book.MusicSheetBook`: the server side. Builds the pages from the player's links and the tracking data (so it works with the entities unloaded), sends them (`OpenBookPayload`), and removes a link when the player confirms it (`RemoveLinkPayload`), then sends the book again.
- `book.BookEntry`: one page as the client shows it: melody, name, type, dimension, coordinates (optional) and appearance.
- `tracking.Appearance`: what an entity looks like, stored with its tracking data (`TrackedEntity.appearance`), refreshed whenever the tracking data is (every 5 s while loaded, on unload, after a summon).
- `client.MusicSheetBookScreen`: the book on the client.

### Flow
1. Sneak + right-click with the ocarina, with no creature targeted: the server sends the player's links; the client opens the book. While sneaking, vanilla skips the block's own action, so sneak-clicking a chest opens the book too (vanilla behaviour, kept on purpose).
2. Each page: the entity's name (custom name, or type), its type below if it has a custom name, a picture of it, where it was last seen (dimension, and coordinates if `book.showCoordinates`), the melody on a staff and the keys to press in order.
3. The trash icon asks for confirmation (vanilla confirmation screen). On "Yes" the server removes the link (only the player's own: links are looked up by the player's UUID), shows "<name> has been unlinked." in the action bar and sends the book again, which opens on the same page number (since increment 8, the link after the removed one if the index loses a page).

### Details
- Picture: the client creates an entity of the stored type and loads the stored appearance into it, then draws it like the player in the inventory (it follows the mouse). If the type is unknown, not a living entity, or fails to load, the page has no picture. Links tracked before v0.6.0 have no appearance until the entity is next seen loaded: their picture is the type's default look.
- Appearance: the entity's saved data without a list of vanilla keys that do not change its look or change all the time (position, health, AI state, inventory, owner, custom name...). Unknown (modded) keys are kept, since they may be what gives the entity its look. Removing the volatile keys also keeps the tracking data from being marked as changed on every refresh. Rule: leave out every vanilla key known not to affect the look.
- Keys: shown as one line below the staff ("Space · S · D…"), as the reading player has them bound. Not under each note as first proposed: on the 114-pixel page, key names like "Space" are wider than the gap between notes. The separator ` · ` was kept over `·` alone and a single space, which take less room but are harder to read (compared on in-game screenshots).
- Layout: the book and its "Done" button are centered vertically. Vanilla draws the book at the top of the screen.
- Staff: the gap between notes shrinks for long melodies so they fit (up to 14 pixels). The page has no real room for much longer melodies. Future ideas (user): adjust the gap to the melody's length so every melody takes about the same width, or a layout with two pages side by side. Known issue, left for now: at 16 notes (the configuration maximum) the keys line takes four lines and overlaps the previous-page arrow. At 6 notes (the default) it takes two lines and fits. Lengths in between were not checked.
- `client.Staff`: the staff drawing shared by the ocarina screen and the book (lines, note heights, notes as squares (book) or sprites (ocarina screen)). Each screen sets its own line spacing, note size and colours, since the backgrounds differ (dark game screen, book paper).
- Dimension names: our own translations for the three vanilla dimensions (1.21.1 has none); other dimensions show their id.
- Removing a link does not require the ocarina in hand: the server only checks that the link is the player's.
- A link whose entity has no tracking data is not shown (it should not happen: linking always tracks the entity).
- Trash icon: sprites in `textures/gui/sprites/book/remove*.png` (hand-made since increment 6).

### Config
- `book.showCoordinates`: true. If false the coordinates are not sent to clients at all.

### Not covered by automated tests
- The book screen itself (layout, picture, page buttons, confirmation). The tests check the pages the server builds, the coordinates option, removal, and that the stored appearance recreates the look on a new entity (collar colour, sitting, variant, baby).

## Increment 6 — recipes and assets

- `item.FsItems`: `unfired_ocarina`, a plain item (stack size 1).
- Recipes in `data/familiarsongs/recipe/`, vanilla 1.21.1 format, category `misc`: `unfired_ocarina` (shaped crafting) and `ocarina` (smelting). There is only a smelting recipe, so the smoker, blast furnace and campfire do not accept the unfired ocarina.
- Recipe book unlocks: advancements in `data/familiarsongs/advancement/recipes/misc/`, same format as vanilla's.
- Ocarina screen sprites in `textures/gui/sprites/ocarina/`: `note_button` (11×11, grey), one symbol per note `note_<note>` (11×11) and `clef` (12×29, drawn at twice its size). The button is tinted with the note's colour (`client.NoteColors`) so that its face gets that colour; the symbol is drawn on top without tint. Guide notes and finished attempts are drawn at half opacity, since a sprite cannot be lightened like a plain colour.
- Mod icon: `assets/familiarsongs/icon.png`, the ocarina texture with 2 transparent pixels of padding on each side (20×20), scaled to 160×160 without smoothing, used by both loaders. A rendered alternative (the ocarina in 3D over a music-note background, made with Claude) is kept as `tools/icon/icon-rendered.png`, with the tools that made it.
- Hand-made textures: ocarina, unfired ocarina, note button and symbols, clef, the book's trash icons.

## Increment 7 — effects

### Modules
- `item.OcarinaItem`: the server makes the player use the ocarina while a minigame lasts (`MinigameUtils.startPlaying` / `stopPlaying`); `OcarinaItem.isPlaying` tells whether an entity is playing. Use duration 72000 ticks (longer than any minigame: the server stops the use when the minigame ends). The use animation is `NONE`: the pose is custom, and without its hooks vanilla holds the item as usual.
- `client.OcarinaPose`: the pose, in vanilla code only; each loader calls it from its own hooks. Arm angles, the first-person position, and the `familiarsongs:playing` item property.
- `ocarina_playing.json` (item model): used while the ocarina is played, through the `playing` property in `ocarina.json`'s overrides. Its display transforms set the ocarina's angle, position and size in third and first person.
- `network.OcarinaEffectPayload` (server → client): the success or error animation, sent before `CloseOcarinaPayload`.
- `client.OcarinaScreen`: the screen animations and the F1 toggle.
- `summon.SummonEffects`: effects for a summon, given by the caller; `SummonService` calls them only once the entity has moved (departure: old level and bounding box; arrival: the moved entity). The debug commands pass none.
- `minigame.FamiliarEffects`: the creature's particles (smoke puff, linking notes), sent by the server with `ServerLevel.sendParticles`.
- `particle.FsParticles` and `client.FamiliarNoteParticle`: the `familiarsongs:familiar_note` particle type, with vanilla's note texture (`particles/familiar_note.json`).

### Loader hooks
- NeoForge: the arm pose is a custom `HumanoidModel.ArmPose` (enum extension, `META-INF/enumextensions.json`) returned by `IClientItemExtensions.getArmPose`; first person uses `IClientItemExtensions.applyForgeHandTransform`. The `playing` property is registered with `ItemProperties.register`. In first person, the other hand is hidden by cancelling its `RenderHandEvent`.
- Fabric: mixins on `HumanoidModel.poseRightArm` / `poseLeftArm` (pose) and `ItemInHandRenderer.renderArmWithItem` (first person); the property is registered with `FabricModelPredicateProviderRegistry`. The same `renderArmWithItem` mixin skips the other hand in first person.
- Both loaders: a mixin skips `AnimationUtils.bobModelPart` in `HumanoidModel.setupAnim` while playing (the idle sway); NeoForge has no hook after the model setup, where vanilla adds the sway.
- Both loaders: a mixin on `ItemInHandLayer.renderArmWithItem` skips the item of the arm without the ocarina (third person). It applies to any entity drawn with that layer, only while it is playing.
- Particle type: registered like the items (NeoForge `RegisterEvent`, Fabric `Registry.register`); its provider with NeoForge's `RegisterParticleProvidersEvent` and Fabric's `ParticleFactoryRegistry`.

### Details
- In 1.21.1 vanilla hides the other hand in first person only while a bow or crossbow is drawn (`ItemInHandRenderer.evaluateWhichHandsToRender`); the ocarina does the same in first and third person.
- While an entity uses an item, vanilla only poses the arm that holds it; the hook poses both arms there, so crouching still lowers them as vanilla does.
- In 1.21.1 vanilla has no first-person transform for `TOOT_HORN` (the goat horn's animation), so with it the item was drawn at its raw position, too big and cut by the screen edge. This is why the pose is custom.
- The third-person display transform was worked out numerically from vanilla's transform chain (body, arm, `ItemInHandLayer`, display transform) with the target angle and position, then checked on screenshots. The ocarina is placed so that none of its pixels are inside the arms or the head.
- First person: the hand projection always uses a 70° field of view, whatever the player's setting, so the ocarina's position on screen is the same for everyone.
- No arm swing: the ocarina's use and its sneak-click on a creature return `CONSUME` instead of `SUCCESS`. Vanilla swings the arm only for `SUCCESS`, on the client and in the server's broadcast. Opening the book returns `SUCCESS` on the client, so it swings.
- During the summon cooldown vanilla does not call the item at all (on both sides), so there is no swing and nothing happens, as before.
- Note particle: sent by the server (`ServerLevel.sendParticles`) half a block in front of the player's eyes. Note particles take their colour from a note block note (0–24); the notes' pitches match notes 8, 11, 15, 17 and 20.
- Creature particles: the puff is vanilla's `POOF` (the smoke of a dying mob), 20 particles over the bounding box; a cross-dimension summon shows the departure in the old dimension. Vanilla's note particle lasts 6 ticks and rises fast, so the linking notes use their own particle: vanilla's note texture and colours, with the movement and lifetime (16 ticks) of vanilla's heart particle. They are placed like the taming hearts: a random point of the creature's box, 0.5 blocks higher.
- Summon wait: the summon minigame shows its message through `SummonService`'s waiting hook. A vanilla action-bar message lasts 60 ticks and fades out during the last 20 (`Gui`), so the hook repeats it every 40 ticks and it stays fully visible.
- The client opens the ocarina screen before it learns the player is using the item: the screen payload is sent before the server starts the use. With no screen open, vanilla stops the use as soon as the use key is released.
- Whether an entity is playing is read from the hand in use, not from vanilla's item in use: a client that starts tracking a player who is already playing receives the "using an item" flag before the held items, and vanilla then keeps an empty item in use on that client. Such a player was shown without the pose (found on screenshots).
- Left hand: vanilla mirrors a display transform's position and rotation for the left hand, but not the sprite, so an asymmetric item is not drawn as a mirror image; the ocarina left the mouth when played in the off hand or by a left-handed player (found on screenshots). The left-hand transforms of `ocarina_playing.json` add a half turn of the item (third person [89, -25, 76], first person [180, 0, -140], worked out numerically), which makes them the mirror of the right-hand ones. In first person the off-hand ocarina looks the same as the main-hand one.

### Limitations
- Refused links do not swing the arm (see SPEC §13, Effects): the client cannot know whether the entity is already linked or whether the limit is reached. Keeping the swing for the refusals the client can tell (wild mob, another player's pet) was possible, but not for all, so no refusal swings.
- The ocarina sits just below the mouth: the arms cannot bend, and it rests on the hands.
- A client without the mod cannot decode the familiar note particle; the mod's items already require it on the client.
- Other mods that change how held items or arms are drawn may conflict with the pose: on Fabric the first-person hook replaces vanilla's drawing of the held item while playing, and on both loaders the arms are posed by the mod. Not tested with such mods.

### Not covered by automated tests
- The pose, the particles and the screen animations (checked on screenshots: both loaders for the pose and the linking notes). The tests check that the player is shown playing during each minigame until its definitive end, the off-hand ocarina, that clicking a creature to link returns `CONSUME`, and that the summon effects are called with the old position and the moved entity, and not on a failed summon.
- The no-swing result of the right-click summon on the client: game tests run no client. Covered by the client tests since increment 10.
- Checked on screenshots, NeoForge only: the pose with slim and wide arms, with a chestplate, in a boat, in the off hand, for a left-handed player, and for a player who comes into view while playing. Not seen: the pose while gliding with an elytra, and the animation timing at real speed.
- The summon wait message: the tests check when the waiting hook is called (not for an immediate result, once when the wait starts, not after the result), but not its 40-tick repetition, which depends on how long the chunk takes to load, nor the message on screen.

## Increment 8 — book index

- `client.MusicSheetBookScreen`: index pages first, then one page per link; the page indicator counts both. It splits the links into index pages by asking the layout how many fit in each page's area (the first index page has the "Index" title), and asks the layout for one widget per link. It also maps the configured style to its layout (`layoutFor`). Client only: the server sends the same pages as before.
- `client.BookIndexLayout`: the layout of the index pages; it knows nothing of the screen, which gives it each link's name, page, picture and action (`Link`). `GridIndexLayout`: 3 × 3 cells of 38 × 37, 9 links per page (64 links, the configuration maximum, take 8 index pages); the hovered cell is shaded and its creature follows the mouse, the others are still and turned slightly sideways. `ListIndexLayout`: rows of 10, 11 on the first index page and 12 on the others (6 index pages for 64 links).
- `client.BookDrawing`: the book's colours and the drawing helpers the screen and the layouts share (a creature's picture in a box, text cut with "…").
- Links in both layouts are buttons (keyboard focus and narration as vanilla buttons, `client.PageTurnButton`), which play the page-turn sound. Names that do not fit end in "…".
- Back to index: vanilla's `widget/page_backward` sprite (and its highlighted version) drawn with a quarter turn, 13×23, on the page indicator's line so it does not cover the link's name. No new texture.
- Pages are rebuilt on each page change (`rebuildWidgets`), since the index links and the back button depend on the page.
- `config.FsClientConfig`: client config (`ModConfig.Type.CLIENT`), `config/familiarsongs-client.toml`, `book.indexStyle` = `GRID` or `LIST`. Read when the book opens.

### Limitations
- The index draws names as plain text, so a custom name's colour or formatting (possible with commands, not with an anvil) shows only on the link's page.
- Turning a page rebuilds the widgets, so keyboard focus goes back to the start of the page.

### Not covered by automated tests
- Since increment 9, the client tests cover the index clicks in both styles, the number of links per index page, a single link and the empty book, and since increment 10 keyboard use (Tab and Enter).
- The whole index (game tests run no client). Checked in a headless client on both loaders, in both styles: index pages with 30 and 64 links, and scripted clicks (a link opens its page, the arrow goes back to the first page, the last link of the second index page). The clicks found an error in the list's page split (the first index page counted with the capacity of the others), fixed before the commit. A review of the change found that the empty book showed the trash button, and clicking it crashed; fixed, and the click on an empty book was checked before and after the fix. Not checked: switching the style through the file (the screenshots chose it in code), the arrow's highlighted sprite, keyboard navigation.

## Increment 9 — client tests

- Source set `clienttest` (all modules), compiled into each loader like `gametest` and never into the mod's jar. Run tasks: `:fabric:runClientTest` (Loom) and `:neoforge:runClientTest` (ModDevGradle), game directory `build/clienttest`.
- `clienttest.harness.ClientTestRunner`: waits until the game has loaded, turns off the accessibility onboarding screen and pause on lost focus, deletes the previous `clienttest` world and creates a flat creative one (seed 0), lets it settle for 20 ticks, then runs the tests. If the world has not opened within 6000 ticks (about 5 minutes, deliberately loose), the run fails with "startup" in the report; checked on NeoForge with the limit lowered. At the end it writes `clienttest-report.txt` and closes the game (`Minecraft.stop`) if every test passed; otherwise it stops the process with exit code 1 (`Runtime.halt`, after flushing the log), so the Gradle task fails. Checked on both loaders, both ways.
- The book tests open the book with made-up links ("Pet 01"…, default look) through `OcarinaClient.onOpenBook`, and set the index style through `FsClientConfig`. They need no server data.
- Clicks go through `Screen.mouseClicked` / `mouseReleased` at the widget's centre, so they follow the same path as a real click; mouse movement (hover) is not simulated.

### Not covered
- The CI job is new; whether software rendering is reliable on GitHub's runners is seen on its first runs.
- Hover is not simulated. Keyboard input goes through the screen's or the key mapping's handlers, not GLFW (see increment 10).

## Increment 10 — client tests for manual checks

- `OcarinaClientTests`, with the player holding only an ocarina:
  - the right-click summon opens the ocarina screen without swinging the arm;
  - sneak + right-click opens the book and swings the arm;
  - a wrong melody (6 notes) closes the ocarina screen after its error animation (350 ms) and well before the inactivity timeout;
  - F1 hides the ocarina screen and shows it again.
- `BookClientTests`: Tab reaches an index link and Enter opens its page.
- Harness additions:
  - `ClientTest.onServer` runs an action on the integrated server and waits for it;
  - `TestContext.pressKey` sends a key to the open screen;
  - `TestContext.click(KeyMapping)` clicks a key mapping in the game (handled on the next tick, as a real click);
  - `TestContext.hold` holds a key mapping down;
  - the runner releases every key mapping after each test.
- `OcarinaScreen.isHidden()`: a getter added so the F1 test can read the state.
- Each new test was checked by putting its bug back (swing on the summon and none on the book, no wait for the animation, no F1, links ignoring Enter): each failed.

### Not covered
- A key still held down when a minigame ends: the game reads the physical key state from GLFW, which the harness does not change.
- The arm swing of sneak + right-click on a creature (covered by the game test's `CONSUME` check).

## Increment 11 — config screen

- See Multi-loader, Config.
- Client test (`ConfigClientTests`): opens the screen the way the loader's mod list does (NeoForge: `IConfigScreenFactory.getForMod`; Fabric: Mod Menu's `ModMenu.getConfigScreen`, outside its API package), and checks the title and that both the client and the server settings can be edited in a singleplayer world. Checked to fail without the registration, on both loaders. Fabric's client tests compile against Mod Menu (`modClienttestCompileOnly`, through `loom.createRemapConfigurations`).
- Harness: `TestContext.widgets()` also returns the widgets inside containers (e.g. a list's entries).
- Checked once in a temporary test, NeoForge only: each section's screen shows its translated option names, with tooltips.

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
- `FsClientConfig` (common): client config, registered the same way as `ModConfig.Type.CLIENT`; written to `config/familiarsongs-client.toml`. Not synced: each player has their own.
- `common` compiles against Forge Config API Port's `forgeconfigapiport-common-neoforgeapi` artifact (NeoForge's config classes without a loader). Its own maven (`maven.fuzs.net`) was not reachable from the development environment, so it is taken from the author's GitHub mirror (`raw.githubusercontent.com/Fuzss/modresources/main/maven/`), suggested by the user.
- That artifact's only class with Minecraft types (`TranslatableEnum`) uses Fabric's intermediary names, so `common` must not use it.
- Config screen: NeoForge's `ConfigurationScreen`, built from the config specs. NeoForge registers it as the mod's `IConfigScreenFactory` (client entry point). Fabric registers it with Forge Config API Port's `ConfigScreenFactoryRegistry`; Forge Config API Port gives it to Mod Menu through its own `modmenu` entrypoint, so the mod has no Mod Menu dependency. Mod Menu is added to Fabric's development runs only (`modLocalRuntime`).
- Every option and section has a translation key, `familiarsongs.configuration.<name>` (`FsConfig.key`); the tooltips are the options' comments. Labels longer than about 28 characters are cut off by the screen (seen on a screenshot); the Spanish ones were only checked by length. Enum values are shown as their names: translating them needs Forge Config API Port's `TranslatableEnum`, which `common` cannot use.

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
