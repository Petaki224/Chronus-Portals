<p align="center"><img src="Chronus.jpg" alt="Chronus" width="200"></p>

# ChronusPortals

Portals to other servers of the [Chronus](https://github.com/Petaki224/Chronus) network, like AdvancedPortals on a Velocity network: a box of water that sends whoever walks in to a server.

## Dependencies

| | |
|---|---|
| Minecraft | 1.2.5 – 1.6.4 (tested on CraftBukkit 1.2.5, 1.4.7 and 1.6.4) |
| Server types | CraftBukkit and Bukkit-based servers (Tekkit, MCPC+) |
| Java | 6 or newer |
| Required | the server must be behind **Chronus**: the portals send players through it |
| Optional | **WorldEdit** (tested with 5.3), to select a portal's box instead of typing its corners |

> **Keep the server private.** Behind Chronus the server runs in offline mode, so it accepts anyone with any name. Anything that can reach its port without going through Chronus can join as someone else, as an op too, with every `/cportal` command. That includes players from outside, other programs on the same machine and other containers on the same Docker network. Give the server a network of its own with only Chronus on it, or firewall its port so only Chronus's address gets in (see [Preparing the servers](https://github.com/Petaki224/Chronus#preparing-the-servers) in the Chronus README).

## Setup

1. Put `ChronusPortals.jar` in `plugins/` of the server with the portals (usually the hub). Add WorldEdit too if you want to select boxes with it.
2. Restart the server. The plugin writes `plugins/ChronusPortals/config.yml`.
3. Build a frame for the portal (any blocks).
4. Select the inside of the frame with WorldEdit: `//wand` and click two opposite corners, or `//pos1` and `//pos2`.
5. Run `/cportal create <name> <server>`. `<server>` is a name from `[servers]` in `chronus.toml`.
6. Fill the box with water, for example with `//set water`. The water does not flow out of it.

Without WorldEdit, or from the console, give the world and two opposite corners:

```
/cportal create survival survival world -5 64 -29 5 73 -29
```

## Commands

| Command | What it does | Permission |
|---|---|---|
| `/cportal create <name> <server>` | makes a portal from your WorldEdit selection (players only) | `chronusportals.admin` |
| `/cportal create <name> <server> <world> <x1> <y1> <z1> <x2> <y2> <z2>` | makes a portal from two corners (players and console) | `chronusportals.admin` |
| `/cportal remove <name>` | removes a portal (the blocks stay) | `chronusportals.admin` |
| `/cportal list` | lists the portals, their servers and their boxes | `chronusportals.admin` |

`create` with a name that already exists replaces that portal. A portal name is 1 – 32 of `a-z`, `0-9`, `_` and `-`; a server name follows `chronus.toml` (1 – 16 of the same characters). Both are made lower case.

## Permissions

| Permission | Default | Gives |
|---|---|---|
| `chronusportals.admin` | ops | every `/cportal` command |
| `chronus.server` | everyone | Chronus's `/server` and `/server <name>` on this server (see [Permissions](https://github.com/Petaki224/Chronus#permissions) in the Chronus README) |

Going through a portal needs no permission: every player can. With a permission plugin, give `chronusportals.admin` to the groups that may build portals (groups with `*` already have it).

A portal is no lock: to keep players off a server, use that server's own whitelist. Protect the frame and the water with a region plugin (WorldGuard, for example), or players with build rights nearby can break it.

## Going through a portal

- A player who steps into water inside a portal's box is sent to its server.
- A player who arrives inside a portal (back from that server, where they left) is not sent again until they step out of it.
- A player is sent at most once every 2 seconds, however quickly they step in and out.
- A move that another plugin blocked (a freeze, a jail, a login plugin) sends nobody.
- If Chronus refuses the switch (the server runs another Minecraft version, or it is down), the player gets the reason in chat and is pushed back out of the portal after a second.
- A player connected to the server directly, not through Chronus, gets *"This portal only works through the Chronus proxy."*

## Configuration

`plugins/ChronusPortals/config.yml`:

| Setting | Default | Meaning |
|---|---|---|
| `trigger-blocks` | `[WATER, STATIONARY_WATER]` | the blocks inside the box that send a player (Bukkit material names) |
| `stop-flow` | `true` | water and lava inside a portal do not flow out of it |
| `throwback` | `0.7` | how hard a player the switch failed for is pushed back out, from `0` (not at all) to `4`; another value is logged and `0.7` is used |
| `spawn-on-join` | `false` | every player who joins (also back from another server) lands on the spawn of the main world, not where they left. Like EssentialsX's spawn-on-join on a modern hub. Off: Bukkit's own behaviour, the spot where they left (often inside the portal) |
| `always-day` | `false` | it is always day (noon) in this server's normal worlds: the clock is set back every 5 seconds, since Minecraft before 1.6 has no `doDaylightCycle`. Handy on a hub |

The portals themselves are kept in `plugins/ChronusPortals/portals.yml`, written by `/cportal`:

```yaml
survival:
  server: survival
  world: world
  min: -5,64,-29
  max: 5,73,-29
```

Each save keeps the previous file as `portals.yml.bak`. If `portals.yml` cannot be read (a typing mistake, for example), or a portal in it is incomplete, the server log says what is wrong. The portals that could be read still work, but `/cportal create` and `remove` are refused until the file is fixed and the server restarted, so a save never overwrites what is in it. `/cportal list` shows the problem too.

## Building from source

Built against a CraftBukkit 1.2.5 jar (the oldest API, so it runs on every later one), also as Java 6 bytecode with a JDK 8. The jar is not bundled: put CraftBukkit 1.2.5-R5.1 (SHA-256 `564ec7165be062a9df0120754aecf1bea2ead5eff99ec8fa249f3db22b0386ca`) in `deps/craftbukkit.jar`, then:

```
mvn package        # gives target/ChronusPortals.jar, after the unit tests
./build.sh         # the same in Docker; checks the SHA-256 of deps/craftbukkit.jar first
```

## License

Copyright (C) 2026 Evius. Licensed under the GNU General Public License v3.0, see [LICENSE](LICENSE). Part of [Chronus](https://github.com/Petaki224/Chronus), the proxy for Minecraft 1.2.5 to 1.6.4.
