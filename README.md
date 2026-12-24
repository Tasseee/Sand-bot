# Perfect Sand Harvester 6.9.0

Fabric client mod for Minecraft **1.21.11**.

## Project setup

- Java: 21
- Minecraft: 1.21.11
- Yarn mappings: 1.21.11+build.6
- Fabric Loader: 0.20.1
- Fabric API: 0.141.7+1.21.11
- Fabric Loom Remap: 1.14.10

## Controls

- **Right Shift** toggles the harvester on/off.
- **J** opens the settings screen.
- **K** opens the statistics dashboard.
- **L** opens the live HUD editor. Position and scale are adjustable; keys can be rebound in Minecraft's Controls menu.
- The settings screen has a feature page and a tuning page. Changes are saved to the local JSON config.
- HugoSMP mode can be disabled independently. With it off, the mod does not run `/order sand` and skips the extra RTP-menu click.

## Upgrades in 6.0

- Movable and scalable live HUD with an in-game preview editor.
- Statistics dashboard for session totals, lifetime totals, achievement progress and average sand-scan time.
- Smart HUD notifications for status and event messages.
- Player safety detection: when another visible player enters the configured radius, farming pauses and can automatically trigger RTP. The mod does not turn toward or repeatedly crouch at other players.
- Automatic pause when the player disconnects, preventing farming from silently resuming after reconnect.
- Achievement notifications for lifetime sand milestones.
- Rebindable dashboard and HUD-editor keybinds through Minecraft Controls.
- Configurable player-detection radius, HUD position and HUD scale.


- A* pathfinding for reaching sand and dropped items, with the previous safe-direction movement as fallback.
- Smart inventory capacity detection: a partially filled sand stack still counts as available space.
- HugoSMP order-menu recognition using menu titles and item names before interacting; button labels are searched before configured fallback slots are used.
- Two-page settings GUI with switches and sliders for ranges and behavior.
- Cached sand scans that refresh after a timer or enough movement.
- Anti-stuck recovery with alternate route attempts and optional RTP fallback.
- Live HUD session totals and sand-per-hour estimate.
- Shovel manager that prioritizes tool tier and remaining durability, then switches away from worn-out tools.
- GitHub Actions build artifacts on pushes, plus automatic GitHub Releases when a `v*` version tag is pushed.

## Build a JAR on GitHub

Every push to `main` starts the GitHub Actions build.

1. Open the repository's Actions tab.
2. Select **Build Fabric mod**.
3. Open the latest successful run.
4. Download the `perfectsandharvester-jar` artifact.
5. Put the release JAR into your Minecraft 1.21.11 mods folder together with Fabric API.

Pushing a tag such as `v6.0.0` also creates a GitHub Release and attaches the remapped JAR automatically.

## Build locally on Windows

Install JDK 21 and Gradle 9.2.1, then open a terminal in this repository:

    gradle --version
    gradle clean build

The remapped release JAR is written to `build/libs`. The `-dev.jar` and `-sources.jar` files are not the release mod.

## Configuration

After the first launch, settings are stored in:

    .minecraft/config/perfectsandharvester.json

Menu-slot values are fallback settings for HugoSMP layouts that do not expose recognizable item labels. Menu recognition is deliberately required before the automation interacts with a container.

## Important

Automated gameplay may be restricted by a multiplayer server's rules or anti-cheat. Check the server rules before using the mod. This project does not guarantee compatibility with server-side menus or commands.

## Measuring performance

With the performance monitor enabled, `latest.log` gets one `[PSH metrics]` line per minute of active farming: blocks per minute, average break interval, approach time, movement stops, failed targets, scan times and mod tick time. Compare versions in the same area with the same shovel and reset the area between runs.


## Profiles, inventory and HUD

- Four built-in profiles: balanced, scan-focused, careful and HugoSMP order.
- Three local profile slots save and restore the full configuration under `config/perfectsandharvester-profiles/`.
- Inventory fullness is configurable from 50% to 100%; the Order command, page count, slot fallbacks and click delay are editable in settings.
- Press `P` to pause and resume without resetting the current session. Right Shift remains Start/Stop.
- The HUD can show occupied inventory slots and the held tool's remaining durability. The dashboard includes average break interval and a rolling 12-minute sand-rate chart.
