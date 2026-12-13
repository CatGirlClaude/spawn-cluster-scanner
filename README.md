# MobScanner (`mobscanner`)

A lightweight, strictly **client-side, read-only** Fabric mod for **Minecraft 26.2** that passively logs Hypixel SkyBlock mob spawns, despawns, and periodic entity censuses to compact JSONL files for offline spawn-cluster and rate analysis.

---

## Safety & Read-Only Guarantees

- **Strictly passive observation**: MobScanner never sends packets, modifies movement or camera state, interacts with entities, or automates gameplay.
- **Zero mixins**: Built purely on standard Fabric API client event hooks (`ClientEntityEvents`, `ClientTickEvents`, `ClientCommandRegistrationCallback`, `ClientPlayConnectionEvents`, `ClientLevelEvents`, `ClientLifecycleEvents`, and `HudElementRegistry`).
- **OFF by default**: Never records automatically upon joining a server or loading a world. Recording starts only when you explicitly run `/mobscan start`.
- **Auto-stop on transitions**: If recording is active and you disconnect, switch worlds/dimensions, or change Hypixel SkyBlock islands (detected via the Tab List `Area:` entry), MobScanner automatically flushes, closes the log file, stops recording, and prints a summary in chat.
- **Preserves Hypixel Action Bar**: Status messages go to local client chat only, and the minimal recording indicator renders in the top-left corner—never overwriting SkyBlock's Health/Defense/Mana Action Bar.

---

## Requirements & Installation

- **Minecraft**: `26.2`
- **Fabric Loader**: `>= 0.20.1`
- **Fabric API**: `0.161.1+26.2` (or compatible `26.2` release)
- **Java**: `25`
- **External runtime dependencies**: None beyond Fabric API (uses Mojang-bundled Gson).

### Installing

1. Install Fabric Loader (`0.20.1+`) for Minecraft `26.2` and place Fabric API in your `.minecraft/mods/` folder.
2. Drop `mobscanner-1.0.0+26.2.jar` into `.minecraft/mods/`.
3. Launch the game—MobScanner is client-only (`"environment": "client"`) and stays idle until started.

---

## Usage Guide

1. **Move to your target SkyBlock area** (for example, `Void Sepulture`, `Dragon's Nest`, or `Zealot Bruiser Hideout`) before starting a scan so lobby/hub spawns do not pollute your session.
2. **Start recording**:
   ```text
   /mobscan start void_sepulture_spot1
   ```
   - The optional `[label]` is embedded in the output filename and `session_start` event. If omitted, the detected island (or sub-area) is used.
   - MobScanner immediately snapshots all currently loaded `Mob` entity IDs into a `preExisting` set so already-alive mobs are **not** logged as fresh spawns, then writes an initial `session_start` + `census` line.
3. **Stand still for pure spawn coordinates**:
   - While standing still (`playerMoved1s < 0.25` blocks over the last 20 ticks), spawns are tagged `"stationary": true` and counted as **pure spawns** in the HUD and summary.
   - When moving (`"stationary": false`), spawns are still logged with exact initial coordinates and `playerDist`, making it easy to filter out chunk-load / movement artifacts during analysis.
4. **Watch the top-left HUD indicator** (visible only while recording):
   ```text
   MobScan REC | Void Sepulture | Spawns: 42 (39 pure) | STILL
   ```
5. **Tag events or force a census mid-session** *(optional)*:
   - `/mobscan note switched to upper ledge` — writes a timestamped `note` marker at your current coordinates.
   - `/mobscan snapshot` — writes an immediate `census` record of all currently loaded SkyBlock mobs and prints counts in chat.
   - `/mobscan status` — checks recording state (`ON`/`OFF`), detected island & sub-area, elapsed time, spawn counts, and `STILL`/`MOVING` status.
6. **Stop recording**:
   - Run `/mobscan stop` to flush, close the JSONL file, and print a chat summary (file path, duration, total spawns, pure spawns, and per-mob-type counts).
   - Or simply warp to another SkyBlock island / disconnect—MobScanner auto-stops cleanly and writes `session_end` with the transition reason.

---

## Commands (`/mobscan`)

All commands are registered client-side via Fabric `ClientCommands` and never get sent to Hypixel.

| Command | Description |
| :--- | :--- |
| `/mobscan start [label]` | Starts a new JSONL session, snapshots existing mobs into `preExisting`, and logs `session_start` + initial `census`. |
| `/mobscan stop` | Resolves any ready pending tags, writes `session_end`, closes the file, and prints a summary in chat. |
| `/mobscan status` | Displays recording state (`ON`/`OFF`), island, sub-area, elapsed time, total/pure spawn counts, and movement state. |
| `/mobscan note <text>` | Writes a `note` event with timestamp, sub-area, player coordinates, and `<text>` into the active JSONL file. |
| `/mobscan snapshot` | Immediately writes a `census` event of all currently loaded SkyBlock mobs and prints the count breakdown. |

---

## How Detection Works

- **Exact spawn position capture**: On `ClientEntityEvents.ENTITY_LOAD` for any `net.minecraft.world.entity.Mob` not in `preExisting`, MobScanner immediately saves `(x, y, z)`, `spawnTs`, `tick`, `playerX/Y/Z`, `playerDist`, `playerMoved1s`, `stationary`, and (for `EnderMan`) `carriedBlock` **before** the mob wanders.
- **15-tick delayed nametag resolution**: Hypixel spawns mob nametags as separate invisible `ArmorStand` or `Display.TextDisplay` entities 0–5 ticks after the mob itself. Pending mobs are buffered for up to **15 ticks** and matched against candidate tags within `<= 1.25` blocks horizontally and `0.0 <= (tagY - mobY) <= mob.getBbHeight() + 1.6` vertically (preferring tags with parsed HP, closest distance, and tie-breaking by `entityId` closest to `mobId + 1`). When resolved (or on 15-tick timeout with `tagResolved: false`), the `spawn` record uses the **original saved coordinates and `spawnTs`**.
- **Hypixel tag & modifier parsing**: Strips formatting codes (`§.`) into `rawTag`, parses `[LvXX]`, cleaned `name`, `currentHp`/`maxHp` (supporting commas and `k`/`M`/`B` suffixes), `isFullHp` (`|currentHp - maxHp| <= max(1.0, maxHp * 0.01)`), and `modifiers` (`"runic"`, `"corrupted"` from text prefixes and Hypixel formatting).
- **Stationary tracking**: A rolling 20-tick ring buffer sums tick-to-tick player Euclidean displacement (`playerMoved1s`); `stationary` is `true` when `playerMoved1s < 0.25`.
- **Island & Sub-Area detection**:
  - **Sub-Area**: Reads the client sidebar `Scoreboard` (`DisplaySlot.SIDEBAR`) for the line containing `⏣` (e.g. `⏣ Void Sepulture` -> `Void Sepulture`).
  - **Island**: Reads the client Tab List (`ClientPacketListener#getOnlinePlayers()`) for the line starting with `Area:` (e.g. `Area: The End` -> `The End`).

---

## Output Location & JSONL Schema

Logs are written to:

```text
<gameDir>/mobscanner/<yyyy-MM-dd_HH-mm-ss>_<label_or_island>.jsonl
```

Every event is serialized as a single compact JSON object per line and flushed immediately so crashes do not lose recorded data.

### Event Types

1. **`session_start`**
   ```json
   {"type":"session_start","ts":1733870000000,"label":"void_sepulture_spot1","island":"The End","area":"Void Sepulture","player":[-570.0,7.0,-300.0]}
   ```

2. **`spawn`**
   ```json
   {"type":"spawn","ts":1733870001200,"tick":12345,"island":"The End","area":"Void Sepulture","entityId":4821,"entityType":"minecraft:enderman","rawTag":"[Lv85] Voidling Fanatic 750k/750k❤","name":"Voidling Fanatic","level":85,"currentHp":750000,"maxHp":750000,"isFullHp":true,"modifiers":[],"carriedBlock":null,"x":-572.5,"y":7.0,"z":-318.5,"playerX":-570.0,"playerY":7.0,"playerZ":-300.0,"playerDist":18.4,"playerMoved1s":0.0,"stationary":true,"tagResolved":true}
   ```

3. **`despawn`** *(emitted on `ENTITY_UNLOAD` for tracked spawns; `likelyOutOfRange` is `true` when `playerDist > 52.0`)*
   ```json
   {"type":"despawn","ts":1733870012400,"tick":12569,"entityId":4821,"name":"Voidling Fanatic","spawnX":-572.5,"spawnY":7.0,"spawnZ":-318.5,"lastX":-570.1,"lastY":7.0,"lastZ":-315.8,"playerDist":16.2,"likelyOutOfRange":false}
   ```

4. **`census`** *(emitted on start, `/mobscan snapshot`, and automatically every 100 ticks / 5 seconds while recording)*
   ```json
   {"type":"census","ts":1733870005000,"island":"The End","area":"Void Sepulture","player":[-570.0,7.0,-300.0],"counts":{"Voidling Extremist [Lv100]":3,"Voidling Fanatic [Lv85]":14},"mobs":[{"entityId":4821,"entityType":"minecraft:enderman","name":"Voidling Fanatic","level":85,"x":-572.5,"y":7.0,"z":-318.5}]}
   ```

5. **`note`**
   ```json
   {"type":"note","ts":1733870006000,"area":"Void Sepulture","player":[-570.0,7.0,-300.0],"text":"switched to upper ledge"}
   ```

6. **`session_end`** *(`reason`: `"manual"`, `"disconnect"`, `"world_change"`, or `"island_change"`)*
   ```json
   {"type":"session_end","ts":1733870099000,"reason":"manual","totalSpawns":42,"pureSpawns":39}
   ```

---

## Offline Analysis Example

Extract pure, resolved, full-HP spawn coordinates with [`jq`](https://jqlang.github.io/jq/):

```bash
jq -c 'select(.type=="spawn" and .stationary and .tagResolved and .isFullHp) | {name, level, x, y, z, playerDist, modifiers}' \
  ~/.minecraft/mobscanner/*_void_sepulture*.jsonl
```

---

## Building from Source

Requires **JDK 25**. Built with Gradle `9.8.2` and Fabric Loom `1.19-SNAPSHOT` against unobfuscated Minecraft `26.2`:

```bash
./gradlew build
```

This compiles the mod, runs the 11 JUnit 5 unit tests (`SkyblockNametagParserTest`, `MobTagMatcherTest`, `PlayerMovementTrackerTest`, `EventRecordsSerializationTest`), and outputs:

- `build/libs/mobscanner-1.0.0+26.2.jar`
- `build/libs/mobscanner-1.0.0+26.2-sources.jar`
