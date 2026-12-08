
# Cobbleverse Quests

**Version 1.0.0 | Minecraft 1.21.1 | Fabric | Cobblemon 1.8**

Cobbleverse Quests is a customizable quest system for Cobblemon servers, featuring a Pokémon FireRed-inspired interface, rotating quests, in-game administration, configurable rewards, and gameplay progression notifications.

Designed for the Cobbleverse modpack.

## Features

### Player Quest Journal

- Pokémon FireRed-inspired graphical interface.
- Daily, weekly, and event quest tabs.
- Individual quest descriptions and progress tracking.
- Completed and claimed quest indicators.
- In-game reward claiming.
- Multi-item retrieval and partial item turn-ins.

### In-Game Quest Administration

- Create, edit, and delete quests.
- Configure quest titles, descriptions, and categories.
- Configure objectives and required quantities.
- Configure daily, weekly, and event quests.
- Configure reward commands.
- Searchable Pokémon species selector.
- Pokémon type filtering.
- Searchable trainer selector.
- RCT and TBCS trainer source filtering.
- Manual trainer IDs and display names.
- In-game Quest Settings window.
- Customizable journal heading and tab names.
- Configurable daily and weekly quest counts.
- Live journal appearance preview.

### Quest Objectives

- Catch any Pokémon.
- Catch specific Pokémon species.
- Catch Pokémon of specific types.
- Catch Pokémon matching multiple conditions.
- Win Pokémon battles.
- Defeat wild Pokémon.
- Defeat trainers.
- Defeat specific RCT or TBCS trainers.
- Win consecutive battles.
- Retrieve specific items.
- Walk blocks.
- Break blocks.

Multiple Pokémon conditions support ANY and ALL matching modes.

Item retrieval quests support multiple item requirements and partial turn-ins. Items are matched using their registry IDs.

### Quest Rotations

- Automatic daily quest rotations.
- Automatic weekly quest rotations.
- Default rotation limits of 5 daily and 10 weekly quests.
- Configurable rotation limits from 1 to 100 quests per period.
- Weighted random quest selection.
- Immediate rotation resizing when quest counts are changed.
- Existing player progression and reward claims are retained.
- Actual active quest counts depend on the available eligible quests.
- Shared active quest selections across players.
- Independent player progression.
- Event quests independent of daily and weekly rotations.
- Daily and weekly reset handling using the America/Los_Angeles time zone.

### Gameplay Notifications

Quest milestone notifications appear at:

- 25% completion.
- 50% completion.
- 75% completion.
- 100% completion.

Boss bar colors:

| Quest Type | Color |
| --- | --- |
| Daily | Green |
| Weekly | Blue |
| Event | Purple |
| Completed | Gold / Yellow |

Notifications display for approximately four seconds under normal server tick conditions.

Simultaneous notifications are queued, with completion notifications receiving priority.

Event quest completions are announced server-wide. Daily and weekly quest completions do not generate server-wide announcements.

Milestone boss bars and event announcements can be enabled or disabled independently.

### Progress and Reward Protection

- Persistent player quest progress.
- Persistent reward claim tracking.
- Duplicate reward claim prevention.
- Immediate saving of quest completions.
- Immediate saving of reward claims and item turn-ins.
- Periodic saving of ordinary quest progress.
- Progress file backups.
- Disconnect and shutdown save handling.

### Performance

- Batched Pokémon and trainer catalog networking.
- Cached client-side search indexes.
- Optimized quest journal filtering.
- Reduced unnecessary movement processing.
- Batched ordinary progress saves.
- Notification queue limits and disconnect cleanup.

## Requirements

| Component | Version |
| --- | --- |
| Minecraft | 1.21.1 |
| Mod Loader | Fabric |
| Fabric Loader | 0.16.10 or newer |
| Java | 21 or newer |
| Fabric API | Compatible with Minecraft 1.21.1 |
| Cobblemon | 1.8 series |

Developed for Cobbleverse 1.8.

Runtime testing was performed with Cobblemon 1.8.4 and Fabric Loader 0.19.5.

RCT and TBCS integrations require their respective compatible mods for trainer-specific functionality.

## Installation

### Dedicated Server

1. Stop the Minecraft server.
2. Back up the server and existing quest configuration files.
3. Remove any previous Cobbleverse Quests JAR from the mods folder.
4. Place cobbleverse-quests-1.0.0.jar into the server mods folder.
5. Start the server.
6. Check the server console for initialization errors.
7. Configure quests using the in-game administration interface.

Do not install multiple versions of Cobbleverse Quests simultaneously.

### Minecraft Client

Install the matching Cobbleverse Quests JAR into the client's mods folder to access the custom graphical quest journal and administration interface.

### Optional Client Installation

Cobbleverse Quests is required on the server but optional on connecting clients.

Players without the client mod can:

- Join the server.
- Play normally.
- Earn quest progress.
- Receive native boss bar notifications.
- See event quest announcements.

Players without the client mod cannot open the custom player quest journal.

Installing the matching client mod restores access to the journal and previously earned quest progress.

## Commands

| Command | Description |
| --- | --- |
| /quests | Open the player quest journal. |
| /questsadmin | Open the quest administration interface. |
| /questsadmin reload | Reload quest configuration. |
| /questtrainerdebug | Run trainer registry diagnostics. |

Administrative commands are intended for authorized server administrators.

## Configuration

Configuration and player data are stored in:

    config/cobbleverse-quests/

Important files include:

| File | Purpose |
| --- | --- |
| quests.json | Quest definitions. |
| player-progress.json | Player progression and reward claims. |
| player-progress.json.bak | Player progress backup. |
| notifications.json | Gameplay notification settings. |
| rotation-settings.json | Daily and weekly quest rotation limits. |

Keep the entire configuration directory when updating the mod or backing up the server.

Do not delete player-progress.json unless you intentionally want to remove stored player progression.

### Quest Rotation Configuration

The rotation-settings.json file supports:

```json
{
  "dailyQuestCount": 5,
  "weeklyQuestCount": 10
}
```

Both values must be integers between 1 and 100.

Administrators can change these values through the QUEST SETTINGS button in the in-game quest administration interface.

Alternatively, edit rotation-settings.json and run:

    /questsadmin reload

Changes apply to the current rotation without requiring a server restart.

Increasing a limit selects additional eligible quests using their configured selection weights. Decreasing a limit removes quests from the end of the active rotation.

Existing player progress and reward claim records are retained.

Daily and weekly quests that have been active during the current rotation remain protected against objective and reward modifications until that rotation expires.

Event quests are not affected by these limits.


### Notification Configuration

The notifications.json file supports:

```json
{
  "eventAnnouncements": true,
  "milestoneBossBars": true
}
```

Set either option to false to disable that notification feature.

Use /questsadmin reload to reload notification settings.

### Reward Commands

Quest rewards support configurable Minecraft commands executed by the server.

Supported placeholders include:

- {player} — Player username.
- {uuid} — Player UUID.

Example:

    give {player} cobblemon:poke_ball 10

Only use trusted administrator-authored reward commands.

## Updating

When upgrading from an earlier version:

1. Stop the server.
2. Back up the existing configuration directory.
3. Back up the previous mod JAR.
4. Replace the old JAR with the new version.
5. Update clients using the custom quest interface.
6. Start the server and verify existing quest progression.

Do not overwrite existing configuration or player data with fresh files unless intentionally resetting the quest system.

## Building From Source

Requirements:

- JDK 21.
- Gradle 8.12.1.
- Internet access for build dependencies.

Run:

```bash
gradle clean build
```

The compiled JAR is generated in:

    build/libs/

GitHub Actions can also be used to build the project and download the resulting artifact.

## Testing Status

Pre-release builds completed functional runtime testing covering:

- Server startup.
- Player quest journal.
- Quest administration.
- Pokémon species selection.
- Trainer selection.
- General quest progression.
- Pokémon catching.
- Battle quests and consecutive wins.
- RCT and TBCS trainer integration.
- Multi-item retrieval.
- Gameplay notifications.
- Reward claiming and duplicate prevention.
- Quest rotation configuration and reload behavior.
- Optional client compatibility.
- Progress saving and qualitative performance.

The configurable rotation limits, Quest Settings interface, and final UI polish have passed compilation and are pending final combined runtime verification.

Natural daily and weekly rollover, full restart persistence verification, and formal performance benchmarking remain deferred verification items.

## Known Limitations

- The custom player quest journal requires the matching client mod.
- Trainer display names may fall back to registry IDs.
- Ordinary incomplete quest progress is saved periodically rather than after every gameplay action.
- An unexpected server crash may lose recently earned, unsaved ordinary quest progress.
- Performance improvements have not been formally benchmarked.
- Compatibility with other Minecraft versions and mod loaders is not guaranteed.

## License

MIT License.

## Credits

Cobbleverse Quests Project.

Inspired by the Pokémon FireRed interface and designed for the Cobblemon and Cobbleverse communities.

This is an independent community project and is not an official Pokémon, Nintendo, Game Freak, Cobblemon, or Cobbleverse release.
