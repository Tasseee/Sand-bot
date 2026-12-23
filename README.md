# Perfect Sand Harvester

Fabric client mod for Minecraft **1.21.11**.

## Current project setup

- Java: 21
- Minecraft: 1.21.11
- Yarn mappings: 1.21.11+build.6
- Fabric Loader: 0.20.1
- Fabric API: 0.141.7+1.21.11
- Fabric Loom Remap: 1.14.10

## Controls

- **Right Shift** toggles the harvester on/off.
- **J** opens the settings screen.
- In the settings screen, click **HugoSMP mode** to enable or disable HugoSMP-specific automation. The choice is saved to the local config.
- With HugoSMP mode disabled, the mod does not run `/order sand` and does not click the RTP menu. When inventory is full, farming pauses.

## Features

- Search nearby normal sand and mine it with a suitable hotbar shovel.
- Search nearby normal sand and mine it with a suitable hotbar shovel.
- Pick up nearby item entities.
- Pause while a GUI is open.
- Optional food use, danger checks, and water-bucket fall response.
- Optional RTP command and configurable RTP-menu click.
- Optional order menu workflow with container-only slot scanning.
- Local JSON config and statistics.

## Build a JAR on GitHub

Every push to main starts the GitHub Actions build.

1. Open the repository's Actions tab.
2. Select Build Fabric mod.
3. Open the latest successful run.
4. Download the perfectsandharvester-jar artifact.
5. Put the release JAR into your Minecraft 1.21.11 mods folder together with Fabric API.

You can also start a build manually with Actions → Build Fabric mod → Run workflow.

## Build locally on Windows

Install JDK 21 and Gradle 9.2.1, then open a terminal in this repository:

    gradle --version
    gradle clean build

The remapped release JAR is written to build/libs. The -dev.jar and -sources.jar files are not the release mod.

## Configuration

After the first launch, edit:

    .minecraft/config/perfectsandharvester.json

Order-menu slot values are relative to the container area. Servers can change menu layouts; verify the menu and adjust these values before enabling automatic ordering.

## Important

Automated gameplay may be restricted by a multiplayer server's rules or anti-cheat. Check the server rules before using the mod. This project does not guarantee compatibility with server-side menus or commands.
