# Changelog

Changes per version. The GitHub release of a version shows its part of this file.

## 0.2.0

Fixes from a security audit, and a faster portal lookup.

**Fixed**
- A modified client could make the server load or generate far-away chunks by sending far-away positions. Positions are now compared with the portal boxes first, chunks that are not loaded are skipped, and moves more than 10 blocks from the player are ignored (also stops using a portal from a distance).
- A move cancelled by another plugin (freeze, jail, login plugin) no longer sends the player.
- Stepping in and out quickly no longer starts a switch each time: at most once every 2 seconds. The "not through Chronus" log warning appears at most once per player per minute.
- A broken `portals.yml` was overwritten by the next `/cportal`, losing all portals. Now the problem is logged and shown in `/cportal list`, the portals that could be read still work, and `/cportal create` and `remove` are refused until the file is fixed. Saves go through a temporary file and keep `portals.yml.bak`; a failed save is reported.
- Portal names with a dot were lost or damaged another portal. Portal names are now 1-32 of `a-z 0-9 _ -`, server names follow `chronus.toml`; both lower case.
- Only well-formed `/server` checks are answered, at most one per player per 250 ms.
- `throwback` is limited to 0 – 4 (NaN and large values were accepted).
- State is cleared when the plugin is enabled again.

**Changed**
- Faster portal lookup: every water or lava flow and every move was compared with all portals. Portals are now indexed per world and chunk, so only the portals in that chunk are compared. A portal over more than 4096 chunks is compared every time, as before. With overlapping portals the oldest still counts.

**Security and build**
- The CraftBukkit jar it compiles against is checked by SHA-256 on every build (also from the cache, also in `build.sh`); no annotation processors run.
- `build.sh`: the Maven image is pinned by digest, the source is mounted read-only, and a failed copy leaves no container or half jar behind.
- All Maven plugins pinned; the GitHub workflow is split into a read-only build job and a release job. The release text comes from this file.
- 37 unit tests, run on every build.
- `SECURITY.md`: how to report a vulnerability privately.

**Docs**
- README: warning to keep the server private, name rules, cooldown, cancelled moves, what happens with a broken `portals.yml`, that a portal is no lock, and the CraftBukkit SHA-256.

## 0.1.0

First release.
