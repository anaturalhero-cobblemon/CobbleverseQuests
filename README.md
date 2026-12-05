# Cobbleverse Quests — development starter

A server-side Fabric mod project targeting the user's Cobbleverse environment:

- Minecraft 1.21.1
- Fabric Loader (project baseline 0.16.10; compatible with newer 1.21.1 loaders)
- Fabric API 0.116.6+1.21.1
- Cobblemon 1.8.0+1.21.1
- Java 21 bytecode

## Important status

This is **source code / development starter 0.1.0**, not a tested production JAR. It has not been compiled against the exact Cobblemon 1.8.0 server binary in this environment. Build and test it on a separate local/test server before installing it on the live Bisect server. The Cobblemon event signatures are based on the published Cobblemon source API; confirm the dependency resolves and compile before deployment.

## Server-only inventory UI

The quest menu uses Minecraft's built-in 6-row chest screen. The server supplies the inventory contents and a server-only mixin intercepts clicks, so players do not need this mod installed client-side. This avoids custom client screens and custom network packets. The server-only mixin is the critical part; test it with the exact Fabric Loader and Fabric API on the test server.

## Commands

- `/quests` — open the player quest menu.
- `/questsadmin` — open the admin menu (permission level 2 / operator).
- `/questsadmin reload` — reload `config/cobbleverse-quests/quests.json`.

Admin GUI controls in this first pass:

- Left-click a quest: enable/disable it.
- Right-click a quest: increase its required count by 1.
- Click the writable book: create a new template catching quest.
- Click the compass: reload the quest file.

The first admin GUI is deliberately a safe editor starter. It does not yet expose every field (title, objective, target, reward commands) in GUI controls; those remain editable in the JSON file until the richer editor step is implemented.

## Config and data

The mod creates:

- `config/cobbleverse-quests/quests.json` — quest definitions.
- `config/cobbleverse-quests/player-progress.json` — player progress and claim state.

Daily and weekly resets use UTC dates / ISO weeks. Progress is stored outside the world save in the server config folder; keep this file with your server backups.

Each quest definition supports:

```json
{
  "id": "daily_fire_10",
  "title": "Fire Force Recruitment",
  "description": "Catch 10 Fire-type Pokémon.",
  "category": "catching",
  "objective": "catch_type",
  "target": "fire",
  "required": 10,
  "period": "daily",
  "enabled": true,
  "rewardCommands": ["give {player} cobblemon:poke_ball 10"]
}
```

Reward commands run as the server console. Supported placeholders: `{player}` and `{uuid}`. Only put trusted admin-authored commands in the config.

## Expanded quest definitions (development work-in-progress)

Quest definitions now include `conditions`, `matchMode`, and `itemRequirements` fields.

- Multiple species in one condition are alternatives (OR), e.g. Pikachu or Charmander.
- Multiple types in one condition are alternatives (OR), e.g. Water or Fire.
- Multiple condition groups use `matchMode: "ANY"` (one group matches) or `"ALL"` (every group matches).
- Retrieval item requirements use exact registry IDs such as `minecraft:iron_ingot` or `cobblemon:poke_ball`; display names, lore, and enchantments are not used for matching. Multiple item requirement entries are intended to all be fulfilled.

Example Pokémon condition configuration:

```json
{
  "objective": "catch_species",
  "matchMode": "ANY",
  "conditions": [
    { "kind": "species", "values": ["cobblemon:pikachu", "cobblemon:charmander"] },
    { "kind": "type", "values": ["water", "fire"] }
  ]
}
```

For `ALL`, a Pokémon must satisfy every group (for example, be one of the listed species AND be Fire-type). For `ANY`, matching either group is sufficient. A single Pokémon event increments the quest at most once.

**Important implementation status:** the data model and Pokémon condition matcher are present, and catch events are wired to the new multi-condition matcher. Retrieval quests now have a server-side inventory turn-in routine: clicking the retrieval quest in `/quests` removes only the exact registry-ID items still required, supports partial turn-ins across visits, tracks each required item separately, and lets the player claim the reward once all required items have been turned in. A complete admin GUI editor is not yet implemented. Multi-target battle event integration also remains to be verified against the exact Cobblemon 1.8.0 battle event API; the condition matcher supports battle objective definitions, but the battle event hook currently counts only untargeted wins. Do not treat this ZIP as a playable release.

## Objective hooks in this starter

The first release is intentionally focused on these objectives:

- `catch_any`
- `catch_species` (target can be a namespaced species identifier or its path, e.g. `cobblemon:pikachu` or `pikachu`)
- `catch_type` (legacy single-target type tracking; multi-condition catch matching is also supported by the new condition model)
- `battle_win` (player battle winners; wild-capture victory events are excluded; multi-target battle matching still needs event API integration)
- `walk_blocks` (on-foot ground movement)
- `block_break`

Breeding, egg-hatching, and fishing quests are intentionally out of scope and will not be included. The initial quest categories are catching, battling, exploration, and block gathering, with daily and weekly schedules.

## Build

Use JDK 21 and Gradle 8.12.1 or import this folder as a Gradle project in IntelliJ IDEA. Then run:

```bash
gradle build
```

The output JAR will be in `build/libs/`.

If Gradle is not installed, install Gradle 8.12.1 or generate a Gradle wrapper from the project using a local Gradle installation. The build targets Java 21 (`options.release = 21`).

## Safe test procedure

1. Make a copy of the Cobbleverse server or create a separate test instance.
2. Keep the existing live server `/mods` folder untouched.
3. Build this project with JDK 21.
4. Put the resulting JAR only in the test server's `/mods` folder.
5. Start the test server and check `logs/latest.log` for mixin / entrypoint / Cobblemon linkage errors.
6. Join with a normal, unmodified Minecraft client and test `/quests`, catching, battle wins, movement, block breaking, claiming, and admin controls.
7. Only move the JAR and generated config to the live server after the test passes.

## Project layout

- `CobbleverseQuests.java` — Fabric initializer, commands, event hooks.
- `config/QuestConfig.java` — JSON quest definitions.
- `data/ProgressStore.java` — persisted player progress and rewards.
- `gui/QuestMenus.java` — player/admin chest menus.
- `gui/QuestMenuInventory.java` — server-owned menu inventory marker.
- `mixin/ScreenHandlerMixin.java` — server-only click interception for vanilla chest UI.
