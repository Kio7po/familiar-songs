# Ocarina Mod — Specification

Status: AGREED (decisions in §13)
Mod name: **Familiar Songs** (provisional, may change). Mod id: `familiarsongs`.
Target: Minecraft 1.21.1, Fabric and NeoForge: one shared code base with a native build for each loader (see §13, Technical).
Distant reference only (old, do not copy code): https://github.com/noobanidus/dwmh

---

## 1. Overview

The mod adds an **ocarina** item. It links the player's own tamed entities (horses, wolves, cats, …) and summons them from anywhere in the map, even when the entity's chunk is not loaded.

Linking and summoning use a minigame inspired by the ocarina in The Legend of Zelda: the player plays notes with the keyboard.

## 2. Notes and keys

Five notes, the same ones as the Zelda ocarina. Reference mapping given by the user (3DS buttons):

| Note           | 3DS button |
|----------------|------------|
| D (Re)         | L          |
| F (Fa)         | R          |
| A (La)         | Y          |
| B (Si)         | X          |
| High D (Re)    | A          |

- The keyboard keys used to play the notes must be **rebindable**.
- Rhythm is ignored: only the note sequence matters.

## 3. Item and crafting

- Shaped recipe from 7 clay balls, which gives an **unfired ocarina**:
  ```
  C . .
  C C C
  C C C
  ```
- The unfired ocarina must be **cooked** to become a working ocarina.
- The ocarina itself stores no data (see §5).

## 4. Interactions with the ocarina

| Action | Result |
|---|---|
| Sneak + right-click on own tamed entity (not linked) | Starts the **linking** minigame. Overrides the entity's vanilla action. |
| Sneak + right-click on own entity that is already linked | Short message: the entity is already linked. |
| Sneak + right-click with no target entity | Opens the **music sheet book** (§8). |
| Right-click (no sneak) | Opens the **summon** minigame (§7). |
| Right-click on a block/entity with its own action (door, chest, …) | That action has priority. Must not trigger the minigame. |

- Only entities that list the player as their **owner** can be linked. Others' pets cannot be taken.
- If all slots are full, linking is rejected **before** the minigame, with a message saying the maximum was reached. The player must first remove a link from the book.

## 5. Links: storage and rules

- Links are stored **per player**, not in the item. Any ocarina shows the links of the player who uses it.
- Max links per player: **4** (configurable).
  - If the max is lowered, existing links are kept, but no new ones can be made until the count is under the max.
- All melodies of a player must be different.
  - Reusing a melody that is already in use: the player is **warned** that the old entity will be unlinked and can **cancel**. If confirmed, the old link is replaced.
- The player can remove a link from the book, with a confirmation step.
- If a linked entity **dies**, the slot is freed. The player is warned if online.
- Link info (melody, entity type, custom name) must be available even when the entity is unloaded.

## 6. Linking minigame

1. Sneak + right-click own tamed, unlinked entity (slot available).
2. The player and the target entity **cannot move** during the process. External sources (pushes, water, …) can still move the entity.
3. The player plays a melody of the **default length** (6 notes, configurable).
4. The player plays the same melody a **second time**.
   - Match: link confirmed.
   - Mismatch: error sound; the player can try again to match the first melody.
5. Only melodies of the current default length can be created.

## 7. Summon minigame

- Right-click with the ocarina opens the minigame. The player cannot move while summoning.
- After each note, wait a **short delay** (configurable) before trying to match/summon. This lets a longer melody B be played even if a shorter old melody A is a prefix of B, as long as the player does not pause between notes.
- A note sequence that matches no melody does not summon anything.
- When the sequence reaches the longest stored melody length (or the default length, if it is longer) without a match: **error sound** and the minigame closes.
- Correct melody: the entity is summoned next to the player, preferably about 3 blocks in front of them (where they are looking) and on solid ground, and turned to face them. Without solid ground nearby (a player falling or flying), it is summoned in the air.

### 7.1 Melody length changes
- If the default length changes in the config, old melodies are kept and stay playable.

### 7.2 Summon rules
- Works even if the entity's chunk is not loaded.
- The real entity is moved. It must **not** be duplicated, replaced or respawned from a saved copy.
- Space: search for room for the entity up to **4 blocks** from the player (configurable). If there is no room, show a warning. The player flying, swimming or being near lava does not need to be checked.
- If the entity is in a boat, riding something, or being ridden: only the entity is summoned, without vehicle or passengers. If this is not possible, show a generic "cannot be summoned" message.
- Sitting entities keep the sitting state.
- Leashed entities: the leash breaks and drops.
- Other dimension: not required. Not discarded either. If not supported, show a message saying the entity is in another dimension.

## 8. Music sheet book

- Opened with sneak + right-click with no target entity.
- For each link it shows:
  - The keys to press, together with the note representation of each key.
  - Which mob the melody summons (custom name if it has one).
  - A button to remove the link (asks for confirmation).
- An index at the start (one or more pages) lists every link; clicking a link opens its page. By default it is a grid with a picture and the name of each creature; a client option shows a list with names and page numbers instead. Every page but the first has a button back to the first index page.
- Works with the entities unloaded.

## 9. Cancellation

- Any minigame/menu can be closed with Esc, like normal menus.
- The operation is cancelled if the player disconnects, dies, or times out (**30 s** without playing a note, configurable). The same applies if the target entity dies/disappears.
- On cancel, the player and the entity can move again.

## 10. Server authority

- The server validates everything and does not blindly trust the client (ownership, slot limits, melody uniqueness, session state, summon).

## 11. Configuration (initial list)

| Key | Default |
|---|---|
| Max links per player | 4 |
| Melody length | 6 |
| Delay after each note before matching (summon) | 1 s |
| Inactivity timeout | 30 s |
| Summon cooldown | 1 s |
| Require solid ground for summon spot | false |
| Allow cross-dimension summon | false |
| Summon search radius | 4 blocks |
| Show the first melody as a guide while linking | false |
| Show coordinates in the music sheet book | true |
| Music sheet book index style (client, per player) | Grid |

## 12. Development process

- Incremental steps; each step needs the user's approval before continuing.
- Order: doubts → environment → split into increments.
- Suggested increments (to be discussed):
  1. Command for unloaded summon (summon mechanic only, no items).
  2. Links and rules: storage, ownership, limits, death. Still with commands.
  3. Summon minigame with a template item.
  4. Linking minigame.
  5. Music sheet book.
  6. Recipes and final assets.
  7. Effects: showing that a player is playing the ocarina (pose, note particles, ocarina screen animations).
  8. Book index: index pages listing every link, and a button back to the index on every page.
  9. Client test harness: client tests run in a real client, starting with the book index.
  10. Client tests for the checks done by hand so far: the arm swing, the ocarina screen and keyboard use of the book.
  11. Config screen in NeoForge's mod list and in Mod Menu.
- Easier tasks are delegated to cheaper models (Sonnet or Opus depending on the task).

---

## 13. Decisions (answers to the open questions)

### Sound and keys
- **Sound**: vanilla note-block *flute* sound (no custom audio). Vanilla clamps sound pitch to 0.5–2.0 (flute F#4–F#6), so low D4/F4 are not reachable: **all notes are played one octave higher** (D5, F5, A5, B5, D6). This is intentional and documented.
  Pitch values (flute, 1.0 = F#5): D5 = 0.794, F5 = 0.944, A5 = 1.189, B5 = 1.335, D6 = 1.587.
- **Default keys**: WASD + Space (rebindable). Default assignment (inferred by Claude, following the N64 layout where A = low D and the C-buttons are the other 4 notes):
  | Note | Key |
  |---|---|
  | D5 | Space |
  | F5 | S |
  | A5 | D |
  | B5 | A |
  | D6 | W |
  Key conflicts with movement are harmless: the minigame is a screen that captures input.
- Notes are **audible to nearby players**.

### Minigame
- The minigame is a **screen** with a 5-line staff showing the notes played. Being a screen it blocks player movement and closes with Esc.
- Melody reuse warning appears **right after the first play** of the melody (before the confirmation play).
- Summon: if the sequence matches a melody and **no longer melody starts with it**, summon immediately without waiting for the delay.
- Right-click with no links: minigame opens in **free play** mode (error sound when the melody reaches the length limit without a match).
- Sneak + right-click on an entity that cannot be linked (not owned by the player / not ownable): message ("not your pet" / "cannot be linked").
- The ocarina works in **main hand and off-hand**.
- **Short cooldown** after a summon (1 s, configurable).
- The **server runs the minigame** (notes played, delay, timeout, match) and validates everything; the client only shows the staff and sends each note. The client must stay responsive: it shows and plays the player's own note at once, without waiting for the server.
- The player's own note is played by their client; the server plays it for the other nearby players.
- **No server-side movement check** while playing: external sources may move the player, and a client that moves anyway gains nothing.
- **Error and success sounds**: vanilla note-block sounds, error = two low descending bass notes, success = three ascending chime notes. Provisional: they are defined in one place so they are easy to change.
- **Pause with no match**: the notes are kept and the player goes on playing; the error comes only when the sequence reaches the length limit (§7).
- **Damage does not close** the minigame. It closes only for the reasons in §9.
- The summon cooldown is vanilla's **item cooldown** (the grey overlay on the hotbar slot).
- **Linking, ocarina in the off-hand**: vanilla behaviour. The main hand's interaction comes first, and the off-hand ocarina only gets the click if the main hand does nothing with the entity (an empty main hand already makes an owned wolf sit). Linking from the off-hand is not important; to revisit if players find it annoying.
- **Linking, entity still**: its path is stopped and it looks at the player every tick (no saved `NoAI` flag). Cancelled if it gets more than **8 blocks** away (fixed).
- **Linking, melody in use**: the warning comes after the first play, with a warning jingle; playing it the second time confirms the replacement, Esc cancels.
- **Linking, mismatch**: detected when the second play reaches the melody length (like the summon). Error jingle; retries are unlimited until the inactivity timeout.
- **Linking, guide**: the first melody is not shown during the second play by default; a server config option shows it.
- **Linking, between plays**: the notes of the finished attempt are drawn half transparent, the staff clears when the next note is played, a "play it again" message is shown and a short prompt jingle plays (provisional).
- **Ocarina screen**: each note is drawn as a button in the note's colour with its own symbol (Zelda style), and the staff starts with a clef. The book keeps small squares, in the same note colours: its staff is too small for the buttons (a reduced version may be tried later).

### Music sheet book
- **Index pages first, then one page per link**, with the vanilla book look (texture, page arrows), centered on the screen. The index is shown even with a single link, so the book always works the same way.
- **Index style**: a **grid** by default: 3 × 3 cells per page, each with the creature's picture (its stored look) and its name; the tooltip gives the full name and the page. Similar creatures are told apart by their look, which is easier for the eye than a list of names (chosen after comparing both). A client config option (`indexStyle`) switches to the **list**: one line per link with its name and page number, more links per page. Only names are shown, not melodies (cleaner).
- **Back to index**: vanilla's page-turn arrow turned to point up, in the top-left corner of every page but the first.
- Each page shows the entity's name (custom name, or type), a **faithful picture** of it (its stored look: variant, collar, baby...), **where it was last seen** (dimension; coordinates unless the server config turns them off) and its melody on a staff with the keys to press, as the reading player has them bound.
- Removing a link: a **trash icon** (tooltip "Remove link"), then a confirmation screen.
- No links: a single page saying how to link a pet.
- Sneak + right-click with no target entity opens the book, also on a block (vanilla gives the item priority while sneaking).

### Effects
- **Playing pose**: while a minigame lasts, the player uses the ocarina (vanilla item use, seen by every client). Third person: both arms raised to the mouth, following the head's pitch and yaw, without vanilla's idle sway (as with the spyglass). The ocarina rests on the hands, level, with its mouthpiece at the mouth and its body towards the player's left, angled forward; it sits just below the mouth, since Minecraft arms cannot bend. First person: the ocarina alone, centred, its mouthpiece below the crosshair; it is partly cut by the bottom of the screen. No arms are drawn in first person. Only the ocarina is drawn while playing: the item in the other hand, and in first person the bare arm, are hidden, as vanilla does while a bow is drawn.
- **No arm swing** when a minigame starts (right-click, or sneak + right-click on a creature): the player goes straight into the pose. Opening the music sheet book keeps vanilla's swing. Refused links (already linked, wild, not the player's pet, link limit reached) do not swing either: the client decides on the swing when the player clicks, before the server answers, and it cannot know whether the entity is linked or whether the limit is reached.
- **Note particles**: each played note shows a vanilla note particle in front of the player's face, seen by the player and by nearby players. Its colour is the note block colour of the same pitch.
- **Linked creature**: when a link is confirmed, notes rise above the creature, one per note of its melody, in the melody's colours; they appear and move like vanilla's taming hearts. When it is summoned, a puff of smoke shows where it left and where it arrives. Seen by every player nearby. Failed summons and the debug commands show nothing.
- **Summon wait**: when the creature's chunk has to be loaded first, the action bar shows "Summoning <name>…" until the result replaces it. A summon that finishes at once shows only the result.
- **Ocarina screen animations**: each played note pops and leaves a ripple. At the definitive end of a correct melody (a summon whose melody matched, even if the summon then fails; a confirmed link; not after the first linking play), the notes beat inwards and flash white (a quick shrink while turning white, then back to their size and colour). Errors shake the staff: a wrong summon melody, a linking mismatch, a failed link, a linking cancelled because the entity is out of reach. The screen stays open until the animation ends.
- **F1** on the ocarina screen hides it (staff and background blur) and shows it again; notes keep playing while it is hidden.
- Future idea: a small motion of the arms or the ocarina on each note, seen by other players.

### Entities
- Linkable = any entity implementing vanilla `OwnableEntity` whose owner UUID equals the player. Entities without an owner (trap skeleton horses, foxes, allays, ownerless camels…) are excluded. This also covers modded pets.
- Parrot on a shoulder is not an entity in the world: "cannot be summoned right now".
- Linked entity not found at its last known position: the **link is kept** and a "not found" message is shown.
- Linked entity dies while the owner is offline: the owner is **warned on next login**.
- Owner change: if at summon time the owner is no longer the player, the summon fails and the **link is removed**.
- Summon spot: **solid ground NOT required by default** (configurable).
- Cross-dimension summon: **implemented, disabled by default** (config). When disabled: message saying the entity is in another dimension.

### Content
- Unfired ocarina is cooked in the **furnace only**.
- **Unfired ocarina**: stack size 1, next to the ocarina in the creative tab. Furnace: 200 ticks, 0.3 experience (vanilla brick's values). Both recipes unlock in the recipe book like vanilla's (crafting when the player has a clay ball, furnace when they have an unfired ocarina). The crafting shape also works mirrored.
- Textures: placeholder textures may be made with Claude; final ones are hand made by the user. The mod icon is the ocarina texture with transparent padding.
- Messages in the **action bar**. Languages: **English and Spanish**.

### Config
- **Config screen**: NeoForge's generic config screen, in NeoForge's mod list and in Mod Menu (Fabric, through Forge Config API Port). Index style values are shown as their raw names (GRID, LIST).

### Technical
- Mappings: **Mojang official** mappings (if viable with Loom for 1.21.1).
- Loaders: **multi-loader project** (`common`, `fabric`, `neoforge` modules), one jar per loader. Sinytra Connector is no longer the plan: under Connector the Fabric build crashed at start, because Forge Config API Port's Fabric API does not exist on NeoForge.
- Loader-specific code (registration of payloads, key mappings, creative tab entries) lives in the loader modules; what common code needs from the loader at runtime goes through service interfaces found with `ServiceLoader` (the usual multi-loader pattern).
- Config: NeoForge's config API (`ModConfigSpec`). On Fabric it is provided by **Forge Config API Port**; NeoForge has it built in. Server config synced to client.
- Storage: vanilla `SavedData` (world data, indexed by player UUID).
- Git: the user will provide a GitHub repository.
- Testing: dedicated server / game tests for now. Client can be run with screenshots only if really needed.
- Model use: Sonnet subagents for mechanical work (JSON, translations, boilerplate); Opus for design and subtle logic (chunk loading, summoning, server validation).

## 14. Implementation notes

How the spec is implemented, and the decisions taken along the way: see [IMPLEMENTATION_NOTES.md](IMPLEMENTATION_NOTES.md).

How the project is developed and released (branches, versions, CI, tests): see [DEVELOPMENT.md](DEVELOPMENT.md).
