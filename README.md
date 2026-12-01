# ChestSee

Someone on your server keeps stealing from chests? ChestSee writes a log for every container, so you can see who took what and when. Staff can look the logs up in-game.

Only the server needs the mod. Players can join with a vanilla client.

## What gets logged

- who opened the container and when
- which items were added and which were removed
- who broke a container
- hoppers placed underneath a container

Containers: chests, trapped chests, barrels, shulker boxes, hoppers, dispensers, droppers, furnaces, blast furnaces, smokers, brewing stands, chest and hopper minecarts and chest boats. Containers added by other mods are logged as `other`. Crafters are not present in Minecraft 1.20.1.

Double chests are logged for both halves. For furnaces and brewing stands only what the player puts in or takes out is logged, not the smelting itself.

## Commands

Commands need OP level 2.

| Command | What it does |
|---------|--------------|
| `/chestsee inspect` | Toggle inspect mode. Right-click or punch a container (or a minecart) to see its log instead of opening or breaking it |
| `/chestsee lookup <x y z> [page] [dimension]` | Show the log of the container at that position |
| `/chestsee player <name> [page]` | Show everything a player did, across all containers. Click an entry to open that container's log |
| `/chestsee reload` | Reload the config |

Everything also works from the server console and RCON.

## Permissions

LuckPerms is optional. With LuckPerms installed, each command checks its own permission node. If LuckPerms is absent, commands require OP level 2.

| Node | Command |
|------|---------|
| `chestsee.inspect` | `/chestsee inspect` |
| `chestsee.lookup` | `/chestsee lookup` |
| `chestsee.player` | `/chestsee player` |
| `chestsee.reload` | `/chestsee reload` |

For example, grant lookup access to moderators with `/lp group moderator permission set chestsee.lookup true`.

## Where the logs are

Each container gets its own text file inside the world folder:

```
world/ChestLog/
├── Overworld/
│   ├── Chest 120 64 -35.txt
│   ├── Furnace 118 64 -30.txt
│   └── Minecart with Chest 0d5f0c1e-....txt
├── The Nether/
└── The End/
```

Example entry:

```
[01.05.25  12:38:33] Steve
Items Added: [192 gold_ingot, 6 oak_log]
Items Removed: [26 diamond, 2 netherite_ingot]
```

Minecarts and boats move around, so their files are named after the entity UUID instead of a position.

## Config

`config/chestsee.json` is created on the first start. Change it and run `/chestsee reload`, or restart.

```json
{
  "pageSize": 8,
  "retentionDays": 0,
  "maxFileSizeKb": 0,
  "excludedDimensions": [],
  "containers": {
    "chest": true,
    "barrel": true,
    "shulker_box": true,
    "hopper": true,
    "dispenser": true,
    "dropper": true,
    "furnace": true,
    "brewing_stand": true,
    "minecart": true,
    "chest_boat": true,
    "other": true
  }
}
```

| Option | Meaning |
|--------|---------|
| `pageSize` | Entries per page in the commands |
| `retentionDays` | Entries older than this are removed on server start. `0` keeps everything |
| `maxFileSizeKb` | When a log file gets bigger than this, the oldest entries are dropped. `0` means no limit |
| `excludedDimensions` | Dimensions that aren't logged, e.g. `["minecraft:the_nether"]` |
| `containers` | Turn logging off for single container types. `furnace` covers blast furnaces and smokers too, `minecart` covers chest and hopper minecarts, `other` is for containers added by mods |

## Installation

1. Install Minecraft Forge 47.x for Minecraft 1.20.1 on your server.
2. Download ChestSee for your Minecraft version from [Modrinth](https://modrinth.com/mod/chestsee-chestlogger).
3. Put the jar into the `mods` folder and restart the server.

## Versions

This port targets Minecraft 1.20.1:

| Minecraft | Loader |
|-----------|--------|
| 1.20.1 | Forge 47.x |

## Building

```
./gradlew build
```

The jar ends up in `build/libs`. The mod targets Java 17; run Gradle with JDK 21 or another JDK supported by the Gradle wrapper.

## License

MIT, see [LICENSE](LICENSE).
