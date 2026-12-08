# Cow locations on a map: scope

An idea only. 2026-12-07: the drawn map and the pasture list shipped in 1.7.0 and were then taken out (the last version
with them is tag `v1.7.0`); their tables and syncing stay. The notes below are from before.

Status 2026-12-05: owner picked **A, the list, under More, no footer tab, "for now"**; released in 1.6.0 (Pastures.kt). The map is still scoping only. Owner asked for cow locations on open maps with a custom retro-simple layer.
Everything else here is PROPOSED (Claude), not decided.

## What "location" can mean
Nothing on the cows reports a position. So a location is something a person records.

| Option | What you do | Cost |
|---|---|---|
| A. Pasture (proposed first) | Draw each pasture once; tap "Move" and pick one, for one cow or a whole color | Small, works offline |
| B. Dropped pin | Mark where a cow was seen or a calf was born, from the phone's GPS | Adds location permission; pins go stale |
| C. Live tracking | GPS collars | Hardware; a separate project |

## The map itself
- **Drawing:** MapLibre Native for Android (open source), with our own style file: paper background, ink roads, ruled
  boundaries, muted water and woods, serif labels.
- **Data:** OpenStreetMap, cut once to the farm area as one PMTiles file, used from the phone. MapLibre Android reads
  PMTiles from 11.7.0. Needs the "© OpenStreetMap contributors" credit on screen.
- **Not** `tile.openstreetmap.org`: its policy forbids saving areas for offline use.
- **Expect an empty map at home:** farm fences, pastures, tanks and gates are mostly not in OpenStreetMap (INFERRED, not
  checked for this farm). The drawn pastures are the real content.
- **Satellite pictures** would fight the look. Possible as a drawing aid only.

## What it touches
- New tables (pastures, moves): Room v5 and migration, `Sync.kt`, `Merge.kt`, server `TABLES`.
- Phones on 1.5.x skip record kinds they don't know; an old server rejects them, so update the server first.
- Privacy: CLAUDE.md limits internet use; a map download adds a new use and shows a host roughly where the farm is.
  Pasture outlines would go to the sync server. Public repo: no real coordinates in tests or screenshots.
- APK gets bigger (size not measured).

## Phases, each usable alone
1. ~~Named pastures as a list, and "Move" (no map at all).~~ DONE, 1.6.0.
2. The retro map with pasture outlines drawn by tapping corners.
3. "Where am I" and pins.

## Open (owner)
What a location is, whether to start without the map, how the map gets onto the phone.

## Sources
- https://maplibre.org/maplibre-native/android/examples/data/PMTiles/
- https://operations.osmfoundation.org/policies/tiles/
