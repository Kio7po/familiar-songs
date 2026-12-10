# Implementation notes

How the [spec](SPEC.md) is implemented, and decisions taken along the way that the spec did not fix.
Decisions taken by Claude without explicit instructions are marked as such.

## Increment 1 — summon core

### Last known location
- Stored per entity UUID in world data (`familiarsongs_tracked_entities`), together with the entity type and custom name (added in increment 2, for the book).
- Updated when the entity loads, when it is saved away (chunk unload, or riding a player who logs out), every 5 s while loaded, and after each summon.

### Summoning an unloaded entity
- A temporary chunk ticket is added at the last known chunk. The summon completes on a later tick, when the entity appears. The ticket is always released.
- `NOT_FOUND`: the chunk's entities loaded and the entity is not among them.
- `TIMEOUT`: the chunk did not load in time (`chunkLoadTimeoutSeconds`, default 10 s).
- The timeout is measured in **real time, not ticks**. With `/tick sprint` (and on the game test server) ticks run much faster than 50 ms, and a tick-based timeout expired before the chunk could load.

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
- **Same dimension**: the leash is broken right after the move, in the same tick, so the item drops **next to the player**. *(Decision taken by Claude; the spec only said "breaks and drops".)*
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
- `link.LinkStore`: data only (links per player in creation order, an entity → player index, pending notices). World data `familiarsongs_links`.
- `link.LinkService`: every rule. It keeps `LinkStore` and `TrackedEntityStore` in sync: linking starts tracking the entity, unlinking stops it.
- `summon.SummonCheck`: a check that runs on the loaded entity right before it is moved. `LinkService` uses it for ownership, so `SummonService` still knows nothing about links.

### Rules
- **Linkable**: any entity implementing vanilla `OwnableEntity` whose owner UUID is the player's. Entities without an owner give `NOT_LINKABLE`; owned by someone else, `NOT_YOUR_PET`.
- **Limit**: checked before the melody (spec: "rejected before the minigame"). So when the player is full, a melody that would replace another link is rejected too.
- **Melody length**: only the current configured length can be created. Links made with another length stay playable.
- **Server never trusts earlier checks**: `link()` checks every rule again, even if `canLink()`/`checkMelody()` were called before.
- **Owner change**:
  - At summon time: the summon fails (`NOT_OWNER`) and the link is removed (spec §13).
  - *(Decision taken by Claude)*: if the new owner links an entity still linked by the old owner, the old owner's link is removed. The old owner is not notified.
- **Death**: the link is removed and the entity is no longer tracked.
  - Online owner: told at once.
  - Offline owner: told at next login (queued in world data).
  - *(Decision taken by Claude)*: the notice goes to **chat**, not the action bar, so it is not missed (an action bar message lasts a few seconds, and at login the player may not be looking).
- **Entity removed without dying** (discarded by a command or another mod, `DISCARDED`). *(Decision taken by Claude)*: the link is **kept**; the summon will give `NOT_FOUND`. Same as a stale location (spec §13): removing the link could lose data if a mod removes and re-adds the same entity.
- **Parrot on a shoulder**: if an online player carries it, the summon gives `ON_SHOULDER` ("cannot be summoned right now"). On an offline player's shoulder it is not in the world, so the summon gives `NOT_FOUND`.

### Config ranges *(decision taken by Claude)*
- `maxLinks`: 1–64 (default 4).
- `melodyLength`: 1–16 (default 6).

### Debug commands (op level 2)
- Melodies are written as digits: 1 = D5, 2 = F5, 3 = A5, 4 = B5, 5 = D6.
- `/familiarsongs debug link <entity> <melody> [replace]`, `unlink <melody>`, `links`, `play <melody>`.
- `play` summons only on an exact match; the delay/prefix logic belongs to the minigame (increment 3).

### Not covered by automated tests
- Delivery of queued notices at login. The queue itself is tested, but a mock player cannot log out and back in with the same UUID.

## Testing notes (all increments)
- The game test world is reused between runs. Tests at fixed positions must not depend on what earlier runs left there.
- Tests that need chunks to be generated get a large timeout (6000 ticks). The test server runs ticks much faster than 50 ms, so a few hundred ticks can be less than a second.
- Mock players do not tick physics: client-reported state such as "on the ground" must be set by the test.
