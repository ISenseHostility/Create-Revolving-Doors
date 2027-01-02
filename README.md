<div align="center">

<img src="branding/banner.gif" alt="Create: Revolving Doors. Push it. Power it." width="100%">

**Glass revolving doors for [Create](https://modrinth.com/mod/create).**<br>
Push through one to make rotation, or power it and get carried through.

<a href="https://www.curseforge.com/minecraft/mc-mods/create-revolving-doors"><img src="branding/badges/curseforge.png" alt="Download on CurseForge" height="48"></a>
<a href="https://github.com/ISenseHostility/Create-Revolving-Doors/issues"><img src="branding/badges/issues.png" alt="Found a bug? Tell me" height="48"></a>
<a href="LICENSE"><img src="branding/badges/license.png" alt="License: MIT" height="48"></a>

<a href="#versions"><img src="branding/badges/lts-1.20.1.png" alt="LTS version: 1.20.1" height="48"></a>
<a href="#versions"><img src="branding/badges/lts-1.21.1.png" alt="LTS version: 1.21.1" height="48"></a>
<a href="#versions"><img src="branding/badges/lts-26.png" alt="LTS version: 26.x" height="48"></a>

<a href="#versions"><img src="branding/badges/forge.png" alt="Available for Forge" height="48"></a>
<a href="#versions"><img src="branding/badges/neoforge.png" alt="Available for NeoForge" height="48"></a>
<a href="#versions"><img src="branding/badges/fabric.png" alt="Available for Fabric" height="48"></a>
<a href="#versions"><img src="branding/badges/create.png" alt="Requires Create" height="48"></a>

</div>

## What it does

<table>
  <tr>
    <td width="50%" valign="top">
      <img src="branding/stack.gif" alt="A revolving door that gets taller, layer by layer" width="100%">
      <h3>Stack it</h3>
      Every door is one layer of 3x3 blocks. Use another one on it to add a layer, as often as you like. They always turn as one door. Two layers are tall enough for players. Water and lava stop at the door, so it also works under water.
    </td>
    <td width="50%" valign="top">
      <img src="branding/push.gif" alt="Someone pushes a revolving door around, which powers a millstone" width="100%">
      <h3>Push it</h3>
      Walk into a panel and the door turns at 16 RPM. For as long as you push, the shafts above and below it get 64 SU. That is enough for a small machine. If the shafts are overstressed, only the door turns, so you can always get out.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <img src="branding/power.gif" alt="People walk through a powered revolving door in both directions" width="100%">
      <h3>Power it</h3>
      Connect a shaft above or below the middle, and the door carries players, mobs and items to the other side, in both directions at once. That also works on a horse, in a boat, or on a camel if the door has three layers. Villagers walk into a door that turns by themselves. The faster it turns, the farther it throws them out. Stand close by to hear its panels brush along the walls.
    </td>
    <td width="50%" valign="top">
      <img src="branding/redstone.gif" alt="A lamp blinks as a revolving door turns, until a lever locks it with someone inside" width="100%">
      <h3>Wire it</h3>
      A comparator gives a short pulse every quarter turn, for example to count visitors. A redstone signal next to any layer locks the whole door, along with anyone who is halfway through. You hear a click when it locks and unlocks.
    </td>
  </tr>
</table>

<div align="center">
  <img src="branding/screenshot.png" alt="A tall revolving door in the lobby of a building, in Minecraft" width="85%">
</div>

## How to make one

<img src="branding/recipe.gif" alt="Three brass ingots on the top row. Below them a column of two shafts, with two glass panes on either side. This makes two revolving doors." width="384">

One recipe makes two layers, which is exactly one door for players. Hold **Shift** over the item for a summary, or hold **W** to Ponder about it. The texts are in English, Brazilian Portuguese, Dutch, French, German, Italian, Japanese, Korean, Polish, Russian, Simplified Chinese and Spanish.

## Versions

<img src="branding/badges/lts-1.20.1.png" alt="LTS version: 1.20.1" height="36"> <img src="branding/badges/lts-1.21.1.png" alt="LTS version: 1.21.1" height="36"> <img src="branding/badges/lts-26.png" alt="LTS version: 26.x" height="36">

Minecraft **1.20.1**, **1.21.1** and **26.x** are the long-term support (LTS) versions of this mod. All of them have the same features, and new versions of the mod come out for all of them.

| Minecraft | Mod loader | You also need | Support |
| --- | --- | --- | --- |
| 1.20.1 | Forge or NeoForge | [Create](https://modrinth.com/mod/create) 6.0.8 | **LTS** |
| 1.20.1 | Fabric | [Create Fabric](https://modrinth.com/mod/create-fabric) 6.0.8, [Fabric API](https://modrinth.com/mod/fabric-api) | **LTS** |
| 1.21.1 | NeoForge | [Create](https://modrinth.com/mod/create) 6.0.10 | **LTS** |
| 26.1.2 | Fabric | [Create Fly](https://modrinth.com/mod/create-fly) 6.0.9, [Fabric API](https://modrinth.com/mod/fabric-api) | **LTS** |
| 26.2 | Fabric | [Create Fly](https://modrinth.com/mod/create-fly) 6.0.9, [Fabric API](https://modrinth.com/mod/fabric-api) | **LTS** |
| 26.3 | Fabric | [Create Fly](https://modrinth.com/mod/create-fly) 6.0.9, [Fabric API](https://modrinth.com/mod/fabric-api) | **LTS** |

Is your combination not in the table? Then there is no Create for it yet. Create Fly is an unofficial version of Create for newer versions of Minecraft.

Put the jar in your `mods` folder, together with the mods from the table. On a server, both the server and the players need it.

## Building it yourself

You need Java 25 to run Gradle, and Java 17 and 21 for the older versions of Minecraft. Gradle finds them itself if they are installed. On Windows, use `gradlew.bat` instead of `./gradlew`.

| Command | What it does |
| --- | --- |
| `./gradlew build` | Makes all six jars, in `versions/<version>/build/libs` |
| `./gradlew :neoforge-1.21.1:runClient` | Starts the game with Create and this mod |
| `./gradlew :neoforge-1.21.1:runGameTests` | Runs the in-game tests and stops |
| `python3 tools/test_jars.py --accept-eula --only neoforge-1.21.1` | Tests the finished jar on a real server, also in a world from the last release |
| `tools/client_test/run.sh neoforge-1.21.1` | Plays with the doors in the real game, on Linux and without a screen, and takes pictures |

Replace `neoforge-1.21.1` with the name of any other folder in `versions`.

### Where things are

| Folder or file | What is in it |
| --- | --- |
| `shared/all` | Everything that is the same everywhere: how the door moves people, its shape, models, textures and texts |
| `shared/create` | The code for 1.20.1 and 1.21.1, which use Create |
| `shared/create-fly` | The code for 26.x, which uses Create Fly |
| `shared/minecraft-1.20.1` | What 1.20.1 has in another place or format, such as the recipe |
| `versions` | One small project for every version, with its settings and what only that mod loader needs |
| `tools` | The tests with real servers and the real game |
| `releases.json` | Which versions are on CurseForge, and the commit each one was built from |
| `branding` | The pictures on this page, `generate.py` that draws them, and the text for CurseForge |

### Publishing

[`publish.yml`](.github/workflows/publish.yml) uploads all versions to CurseForge when you publish a release on GitHub.

1. Once: add a secret named `CURSEFORGE_TOKEN` and a variable named `CURSEFORGE_PROJECT_ID` to the repository, under **Settings > Secrets and variables > Actions**.
2. Change `mod_version` in `gradle.properties`, and write what is new in `CHANGELOG.md`.
3. Publish a release with that version as its tag, for example `v1.0.0`.

To see what it would do first, start the workflow by hand from the **Actions** page. That is a dry run, unless you turn it off.

## License

[MIT](LICENSE). This is an addon by a fan, not an official part of Create.
