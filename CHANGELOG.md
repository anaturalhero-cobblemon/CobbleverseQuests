
# Changelog

All notable changes to Cobbleverse Quests will be documented in this file.

## [1.0.0] - Initial Stable Release

The first stable release of Cobbleverse Quests, designed for Minecraft 1.21.1, Fabric, Cobblemon 1.8, and Cobbleverse 1.8.

### Added - Player Quest Journal

- Custom Pokémon FireRed-inspired quest journal.
- Daily, weekly, and event quest tabs.
- Quest descriptions and individual progress tracking.
- Quest completion and claimed reward indicators.
- In-game reward claiming.
- Multi-item retrieval interface.
- Scrollable quest lists and detail panels.

### Added - Quest Administration

- Custom graphical quest administration interface.
- In-game quest creation, editing, and deletion.
- Editable quest titles, descriptions, and categories.
- Configurable quest objectives and required quantities.
- Configurable quest periods and reward commands.
- Searchable Pokémon species selector.
- Pokémon type filters.
- Searchable trainer selector.
- RCT and TBCS trainer source filters.
- Manual trainer ID and display name configuration.
- Trainer registry diagnostics.
- Unified Quest Settings window.
- Editable journal heading and tab names.
- Configurable daily and weekly quest counts.
- Direct numeric input and increment/decrement controls.
- Live journal appearance preview.
- Settings revision checks to prevent conflicting edits.

### Added - Quest Objectives

- Catch any Pokémon.
- Catch specific Pokémon species.
- Catch Pokémon of specific types.
- Multi-condition Pokémon matching.
- ANY and ALL condition matching modes.
- General battle victories.
- Wild Pokémon battle victories.
- Trainer battle victories.
- Specific RCT trainer victories.
- Specific TBCS trainer victories.
- Consecutive battle victories.
- Multi-item retrieval quests.
- Walking objectives.
- Block-breaking objectives.

### Added - Item Retrieval

- Multiple required items per quest.
- Partial item turn-ins.
- Individual item requirement tracking.
- Exact registry-ID item matching.
- Protection against removing excess items.
- Completion checks across all required items.
- Combined retrieval progress notifications.

### Added - Quest Rotations

- Automatic daily quest rotations.
- Automatic weekly quest rotations.
- Shared active quest selections.
- Independent player progress tracking.
- Event quests independent of daily and weekly rotations.
- America/Los_Angeles reset time zone.
- Default limits of 5 daily and 10 weekly quests.
- Configurable limits from 1 to 100 quests per period.
- Persistent rotation-settings.json configuration.
- Immediate resizing of active rotations.
- Weighted selection of additional eligible quests.
- Dynamic rotation counts in the administration interface.
- Preservation of existing progress and reward claim records.
- Retained objective and reward editing protections.

### Added - Gameplay Notifications

- Quest milestone boss bars at 25%, 50%, 75%, and 100%.
- Green boss bars for daily quests.
- Blue boss bars for weekly quests.
- Purple boss bars for event quests.
- Gold/yellow boss bars for completed quests.
- Approximately four-second notification duration.
- Queued simultaneous notifications.
- Priority handling for completion notifications.
- Server-wide event quest completion announcements.
- Independent configuration of boss bars and event announcements.
- Notification cleanup on player disconnect and server shutdown.

### Improved - Data Persistence

- Persistent quest progression.
- Persistent reward claim tracking.
- Duplicate reward claim prevention.
- Immediate saving of quest completions.
- Immediate saving of reward claims.
- Immediate saving of item retrieval transactions.
- Periodic saving of ordinary quest progression.
- Player progress backup handling.
- Atomic file replacement where supported.
- Inventory restoration when retrieval data cannot be saved.
- Completion notifications issued after successful completion saves.

### Improved - Performance

- Optimized Pokémon catalog packet batching.
- Optimized trainer catalog packet batching.
- Cached client-side Pokémon search indexes.
- Cached client-side trainer search indexes.
- Cached quest journal filtering.
- Reduced unnecessary movement processing.
- Early filtering of unrelated quest objectives.
- Reduced repeated quest rotation lookups.
- Batched ordinary progress saves.
- Bounded notification queues.
- Player disconnect cleanup.
- Removed temporary battle integration diagnostics.

### Improved - User Interface

- Consistent FireRed-inspired interface styling.
- Consistent window borders and button designs.
- Black editable text fields with white text.
- Improved quest journal action button alignment.
- Consistent species and trainer selector layouts.
- Searchable and scrollable selection lists.
- Centered daily, weekly, and event tabs.
- Matching tab rendering and interaction areas.
- Centered tabs in the journal settings preview.
- Consistent non-bold objective and reward preview headings.

### Changed - Client Compatibility

- Cobbleverse Quests is required on the server.
- Client installation remains optional.
- Players without the client mod can join and earn quest progress.
- Native boss bars and event announcements remain available.
- The custom player quest journal requires the matching client mod.
- Removed the legacy player chest-menu fallback.
- Retained the existing administrative fallback.

### Changed - Release Infrastructure

- Updated official version to 1.0.0.
- Updated mod metadata and description.
- Startup version now reads directly from mod metadata.
- Updated README and installation documentation.
- Added permanent project changelog.

### Compatibility

- Minecraft 1.21.1.
- Fabric Loader 0.16.10 or newer.
- Java 21 or newer.
- Compatible Fabric API for Minecraft 1.21.1.
- Cobblemon 1.8 series.
- Designed for Cobbleverse 1.8.
- Optional RCT and TBCS trainer integrations.

Runtime testing was performed using Cobblemon 1.8.4 and Fabric Loader 0.19.5.

### Testing

Completed functional testing of:

- Server startup.
- Player quest journal.
- Quest administration.
- Pokémon and trainer selectors.
- General and catching objectives.
- Battle objectives and consecutive wins.
- RCT and TBCS trainer integration.
- Multi-item retrieval.
- Gameplay notifications.
- Reward claiming and duplicate prevention.
- Quest rotation configuration and reload behavior.
- Optional client compatibility.
- Progress saving and qualitative performance.

The configurable rotation limits, Quest Settings interface, and final UI polish have passed compilation and are pending final combined runtime verification.

### Known Limitations

- The custom player quest journal requires the matching client mod.
- Trainer display names may fall back to registry IDs.
- Ordinary quest progress is saved periodically.
- Unexpected server crashes may lose recently earned, unsaved ordinary progress.
- Natural daily and weekly rollover verification remains deferred.
- Full server restart persistence verification remains deferred.
- Performance improvements have not been formally benchmarked.
- Compatibility outside the documented Minecraft and Fabric environment is not guaranteed.
