![Waypoints Plus](https://raw.githubusercontent.com/Slogerski/Waypoints-Plus/main/banner.png)

[![Available on Modrinth](https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/available/modrinth_vector.svg)](https://modrinth.com/mod/waypoints-plus)
[![Available on CurseForge](https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/available/curseforge_vector.svg)](https://www.curseforge.com/minecraft/mc-mods/waypoints-plus)
[![Source on GitHub](https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/available/github_vector.svg)](https://github.com/Slogerski/Waypoints-Plus)

![Modrinth Downloads](https://img.shields.io/modrinth/dt/LWEC5GA8?style=flat-square&logo=modrinth&label=Modrinth%20Downloads&color=00AF5C)
![CurseForge Downloads](https://img.shields.io/curseforge/dt/1626803?style=flat-square&logo=curseforge&label=CurseForge%20Downloads&color=F16436)
![GitHub Stars](https://img.shields.io/github/stars/Slogerski/Waypoints-Plus?style=flat-square&logo=github&label=GitHub%20Stars)

**Waypoints Plus** is a client-side Minecraft Fabric mod with custom waypoint icons, editable presets, waypoint grouping and clipboard sharing.

Mark bases, organize locations into profiles and build your own waypoint layouts. Hide coordinate fields with Incognito Mode.

**No server installation is required.**

[Read the documentation](https://slogerski.github.io/Waypoints-Plus/?lang=en)

## Installation

Install [Fabric Loader](https://fabricmc.net/) and [Fabric API](https://modrinth.com/mod/fabric-api), then place the Waypoints Plus JAR for your Minecraft version in your `mods` folder.

Check the **Versions** tab for available builds and their requirements. Use the file marked for your Minecraft version.

Waypoints Plus runs on the client and does not need to be installed on the server.

## Features

<details>
<summary><strong>Creating waypoints</strong></summary>

Save your current position or enter coordinates manually. Choose a name, color, dimension and preset, then select an item or block icon to help identify the location.

Use a chest for storage, a spawner for a farm or a different icon for each base. Keep the classic text-only style when you want something simple.

![Waypoint creation with presets, an item icon and Incognito Mode](https://cdn.modrinth.com/data/cached_images/3966ce1c035a58599e05dd03eb6a783269c7bb61.png)

</details>

<details>
<summary><strong>Icons and the Preset Creator</strong></summary>

Choose from four built-in presets: **Default**, **Default + Icon**, **Single Icon** and **Designed**. Pin favorites to keep them at the top of the preset list.

The **Preset Creator** lets you build your own layout with a live, zoomable preview:

- Move and resize the name, distance, coordinates, profile name and icon.
- Use Minecraft item and block icons, or upload a custom PNG.
- Adjust the background, border, corners and padding.
- Choose which elements expand the background and which can sit outside it.
- Attach elements to other elements or panel edges so they move with changes in text width.
- Import and export presets through the clipboard.

Presets are shared across your servers, worlds and profiles. Individual waypoints can use different item icons without needing a separate preset for each one.

</details>

<details>
<summary><strong>Waypoint Grouping</strong></summary>

**Waypoint Grouping** combines overlapping distant waypoints into a compact marker instead of leaving a pile of labels on screen.

Groups with icons use the Designed layout and display up to four stacked icons. Groups without icons use the lightweight Fastest layout, for example **Home (+ 23 others)** for a group of 24. Both show the nearest waypoint's name. Distance and coordinates follow your visibility settings.

Aim at a group to temporarily show its individual waypoints. Move the crosshair away from the group and its revealed markers to collapse it. No keybind is required, and grouping continues normally while viewing a group or sneaking.

**Waypoint Grouping** is enabled by default. Adjust **Grouping Distance** in Advanced Settings; it defaults to 250 blocks. Nearby waypoints remain separate, and grouping never deletes or merges your saved waypoint data.

</details>

<details>
<summary><strong>Profiles and death waypoints</strong></summary>

Waypoint profiles stay separate for each multiplayer server and singleplayer world.

Create profiles for **Bases**, **Allies**, **Enemies** or **Structures**, or keep an empty profile for a clear view. Switch between them using the menu arrows or keybinds without opening the settings every time.

New waypoints are saved to your active profile.

![Creating and switching waypoint profiles](https://cdn.modrinth.com/data/cached_images/938389823f951be4f36587bcbe79c22213ca6d64.png)

### Optional death waypoints

Death waypoints are **disabled by default**. Enable them in **Advanced Settings** to save future death locations with a date and time.

The dedicated death profile is created when needed. Turning the feature off stops new death waypoints from being created, but keeps existing locations and their profile.

</details>

<details>
<summary><strong>Managing and sharing waypoints</strong></summary>

Edit, delete or select multiple waypoints from one screen. Filter the list by dimension, including custom dimensions used by servers.

The manager shows the newest waypoints first. Filter names as you type, with or without a dimension filter. The bottom bar always sits 8 GUI pixels above the screen edge, even in an empty profile. The list uses the space above it and scrolls when needed. Profile controls, import, export and the bottom buttons stay in place while you scroll.

Export selected waypoints to the clipboard so another player can import them into their active profile. Custom dimensions can be preserved or mapped to another dimension. If an imported waypoint uses a preset that is missing locally, you can choose a replacement.

A **/tp** button is available when the client detects access to the relevant teleport command. Server permissions still apply.

![Waypoint manager with selection, dimension filters, import and export](https://cdn.modrinth.com/data/cached_images/b6f9de709eae6f350144bd33aa11df00c61e456f.png)

</details>

<details>
<summary><strong>Colors and appearance</strong></summary>

Choose colors and transparency with the visual color picker, reuse recent colors and remember a preferred default.

Match the text color to the border, or use a separate default text color for better readability. Select Overworld, Nether, End or a custom dimension when creating or editing a waypoint.

![Waypoint color picker, color history and dimension selection](https://cdn.modrinth.com/data/LWEC5GA8/images/3d4b1615f61bc78a08807640c8458cab041c6960.png)

Waypoint labels face the camera and remain visible through walls and beyond loaded chunks. Optional vertical lasers mark their positions, are hidden by blocks and render only within 250 blocks.

Settings include:

- Background, coordinates, distance and laser visibility.
- Label scale, default text color and background color.
- Background tint based on the border color.
- Cross-dimension visibility with Overworld and Nether 8:1 coordinate conversion.
- Waypoint grouping and its distance threshold.
- Optional death waypoints.
- Menu background effects.
- English and Polish interfaces.

![Waypoint visibility settings and access to Advanced Settings](https://cdn.modrinth.com/data/cached_images/bb4ba45d8538bfcdeafd8899a190d40298340603.png)

</details>

<details>
<summary><strong>Fast Waypoints</strong></summary>

Create a waypoint directly from a short line of text, without opening a menu:

```text
100 64 -250 Meeting point
```

Copy the line and press your **Create Waypoint From Clipboard** keybind. The waypoint is added to your active profile. If the coordinates have no name, it uses **Quick Waypoint**.

Bind **Copy Current Position** to prepare the same format with your own coordinates, ready to paste into a message.

Both shortcuts are unassigned by default and can be configured in Minecraft's **Controls** menu.

[Read the Fast Waypoints guide](https://slogerski.github.io/Waypoints-Plus/?lang=en#fast-waypoints)

</details>

<details>
<summary><strong>Incognito Mode</strong></summary>

Hide coordinate fields in the waypoint creation and editing screens with **Incognito Mode**. Each field displays `****` instead of its value, and your choice is remembered between sessions.

This does not change the saved coordinates or automatically hide information in the world. Coordinates and distance on waypoint labels can be disabled separately in settings.

Before streaming or sharing screenshots, remember that names, landmarks and waypoint directions can still reveal a location.

</details>

## Reference

<details>
<summary><strong>Default controls</strong></summary>

| Action | Default key |
|---|---|
| Create Waypoint | `B` |
| Manage Waypoints | `;` |
| Previous Waypoint Profile | `Left Arrow` |
| Next Waypoint Profile | `Right Arrow` |
| Reload Waypoints From File | Unassigned |
| Create Waypoint From Clipboard | Unassigned |
| Copy Current Position | Unassigned |
| Toggle Waypoint Visibility | Unassigned |
| Toggle Waypoint Grouping | Unassigned |

Change these in Minecraft's **Controls** menu.

**Toggle Waypoint Visibility** hides all waypoint markers and beams until you press the key again or leave the world. Only the key assignment is saved.

**Toggle Waypoint Grouping** switches grouping on or off using the same option as Advanced Settings. This choice is saved.

</details>

<details>
<summary><strong>Performance benchmarks: 1.1.1 on Minecraft 26.3</strong></summary>

These tests used **Waypoints Plus 1.1.1 on Minecraft 26.3**, running through Ogulniega Launcher without Sodium or other optimization mods.

### Results

| Configuration | FPS |
|---|---:|
| 0 waypoints (baseline) | 480-538 |
| 10 waypoints (grouping off) | 480-504 |
| 100 waypoints (grouping off) | 398-410 |
| 1,000 waypoints (grouping off) | 120-128 |
| 1,000 waypoints in 1 group | 520-535 |
| 1,000 waypoints in 6 groups | 475-483 |

Waypoint Grouping reduces the number of markers drawn by combining overlapping waypoints into visual groups.

### Test environment

| Component | Specification |
|---|---|
| Minecraft | 26.3 |
| Fabric Loader | 0.20.1 |
| Launcher | Ogulniega Launcher |
| Installed mods | Waypoints Plus, Fabric API |
| Optimization mods | Disabled |
| CPU | Intel Core i5-1135G7 |
| GPU | Intel Iris Xe Graphics |
| Java | 25.0.1 |
| Resolution | 1920 × 991 |
| Render distance | 2 chunks |
| Simulation distance | 5 chunks |
| GUI scale | 2 |
| VSync | Off |
| Maximum framerate | Unlimited |
| Test world | Void world with one dirt block |

### Notes

- Grouping was disabled for the ungrouped tests.
- The void world was used to minimize world-rendering overhead.
- These are preliminary observed FPS ranges, not averages from repeated benchmark runs.
- Actual performance depends on hardware, waypoint distribution, camera position and rendering settings.

</details>

<details>
<summary><strong>Local data and backups</strong></summary>

Settings, profiles, presets and waypoint files are stored locally in:

```text
config/waypointsplus/
```

Waypoint data uses readable JSON files, with separate files for each server or world. Back up this folder to keep your saved locations and configuration.

After editing waypoint files outside the game, use **Reload Waypoints From File** to load your changes.

</details>

---

[Documentation](https://slogerski.github.io/Waypoints-Plus/?lang=en) · [Source](https://github.com/Slogerski/Waypoints-Plus) · [Buy Me a Coffee](https://buymeacoffee.com/slogerski)

Created by **Slogerski**.
