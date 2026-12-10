# Implementation notes

How the [spec](SPEC.md) is implemented, and decisions taken along the way that the spec did not fix.
Decisions taken by Claude without explicit instructions are marked as such.

## Increment 1 — summon core

### Last known location
- Stored per entity UUID in world data (`familiarsongs_locations`).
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

### Tests
- The game test world is reused between runs. Tests at fixed positions must not depend on what earlier runs left there.
