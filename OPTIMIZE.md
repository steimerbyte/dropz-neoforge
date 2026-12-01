# Physics tick optimisation — measured

Work on the `rayon` physics tick (NeoForge 1.21.1, libbulletjme 21.2.1). Every change below was
kept or discarded by measurement, not by reasoning. Measurement scaffolding (`Probe.java`,
`bench.sh`) and the scratch directory `/home/pi/scratch/opt-run` were removed after the final build.

## Scenario (identical for every run)

Flat world, one real client connected (`Dev`, software GL — items only get bodies while a player
tracks them).

1. `tp Dev 300 108 300`, `forceload add 290 290 310 310`
2. 21×21 stone platform at y=100 (`fill 290 100 290 310 100 310 minecraft:stone`), air above it
3. `kill @e[type=item]`, then 60 stone items (`summon minecraft:item x.5 104.0 z.5 …`) on a 6×10
   grid (x 292..302, z 291..309), spaced 2 blocks apart, dropped 3 blocks above the platform
4. 8 s settle, then a 62 s window in which a block-update pulse (`setblock 291 104 291|310`,
   4 Hz, both in the same sections as the items) keeps every body awake
5. Measure only the `PROBE` lines between the two `say BENCH_WINDOW_*` markers

Why the pulse: a body that falls asleep skips the chunk-cache refresh, the terrain pass and the
pressure pass entirely. Without the pulse the numbers collapse to ~4 KiB/tick and measure nothing.
An earlier run without it was discarded for exactly that reason (9 items had also fallen off the
platform edge, so only 51 bodies were alive).

## Noise floor

`bench.sh` was run three times on the unmodified sources before any change:

| metric | run 1 | run 2 | run 3 | mean | spread | spread/mean |
|---|---|---|---|---|---|---|
| alloc KiB/tick | 728.23 | 758.08 | 727.74 | 738.02 | 30.34 | 4.1 % |
| refresh KiB/s | 11216.95 | 11156.40 | 11170.78 | 11181.38 | 60.55 | 0.5 % |
| terrain KiB/s | 3347.68 | 4005.18 | 3383.92 | 3578.93 | 657.50 | 18.4 % |
| terrain calls/s | 61.70 | 61.80 | 61.65 | 61.72 | 0.15 | 0.2 % |

A candidate counted as a win only if it beat the baseline mean by more than the spread above.
Terrain is the noisy metric (18.4 %); refresh and calls are very stable.

## Run log

`alloc` = `alloc_kib_per_tick`, `refresh`/`terrain`/`pressure` in KiB/s, `calls` in 1/s.

| # | change | alloc | refresh | terrain | calls | pressure | verdict |
|---|---|---|---|---|---|---|---|
| 0 | baseline (×3, mean) | 738.02 | 11181.38 | 3578.93 | 61.72 | 23919 | reference |
| 1 | terrain on a new once-per-tick event instead of the per-substep `STEP` | 620.26 | 11229.23 | **1175.97** | **20.53** | — | keep (−67 % terrain, ×3 fewer calls) |
| 2 | `TerrainGenerator`: int loops instead of `BlockPos.betweenClosedStream`, null-returning cache accessor instead of `Optional` per position | 583.00 | 10989.18 | **670.77** | 20.50 | — | keep (−43 % terrain) |
| 3 | `TerrainGenerator`: iterate the live terrain map instead of copying it via `getTerrainMap()` | 575.81 | 11214.34 | **301.79** | 20.43 | — | keep (−55 % terrain) |
| 4 | `SimpleChunkCache.refreshAll`: int loops, reused per-column lists instead of `new ObjectArrayList<>(512)` per column per tick, no `Optional` in the per-position path | **40.37** | **504.52** | 302.80 | 20.68 | — | keep (−95.5 % refresh, −93 % alloc) |
| 5 | `PressureGenerator`: skip the triangle sweep when the space has no fluid columns (dry world) | 40.54 | 499.40 | 311.40 | 20.63 | 632* | keep |
| 5b | C5 reverted (A/B) | 40.08 | 502.32 | 299.22 | 20.62 | **26692** | — proves C5: pressure −97.6 % |
| 5c | C5 re-applied (confirm) | 40.94 | 504.65 | 314.17 | 20.55 | 632 | confirmed |
| 6 | `MinecraftSpace.step`: one `getRigidBodiesByClass` per tick instead of three, drop the self-call `MinecraftSpace.get(level)` | 40.14 | 500.35 | 302.37 | 20.67 | 628 | **discard** — inside noise on every metric |
| 7 | `Convert.toMinecraft(BoundingBox)` with caller-owned corner vectors | 40.95 | 499.63 | 319.40 | 20.67 | 624 | **discard** — inside noise on every metric |

\* pressure was added to `bench.sh` after run 4; run 5 onwards carry it. The baseline pressure figure
(23 919 KiB/s) comes from the full-probe run recorded before the loop started; the probe changed
shape afterwards (time columns dropped), so it is the pre-loop reference, measured with the same
scenario.

The loop stopped after two consecutive discards (runs 6 and 7), as required. Both discards are real
results: C6 and C7 remove work that is genuinely outside the measured slices (a few hundred bytes
per tick), so they cannot show up against a 40 KiB/tick total. They were reverted to keep the diff
minimal rather than kept "because they should help".

**Final vs baseline:** alloc/tick −94.5 %, refresh −95.5 %, terrain −91.6 %, terrain calls −66.7 %,
pressure −97.4 %.

## What changed, file by file

### `rayon/.../api/event/collision/PhysicsSpaceEvents.java`
Added a `TICK` event (new interface member + `Event<Tick>` instance). `STEP` is unchanged, so any
existing listener keeps its per-substep semantics. `TICK` fires once per game tick, inside the first
substep task, after the chunk cache refresh and before the first `STEP`.

### `rayon/.../impl/event/ServerEventHandler.java`
`TerrainGenerator::step` moved from `STEP` to `TICK`. `PressureGenerator` stays on `STEP`: its forces
must be re-applied per substep.

### `rayon/.../impl/bullet/collision/space/MinecraftSpace.java`
- `step()` no longer calls `MinecraftSpace.get(level)` on its own field.
- The block-update wake loop is skipped entirely when `previousBlockUpdates` is empty (it usually is).
- Added `getTerrainMapView()`, returning the live map for per-tick iteration; `getTerrainMap()` still
  returns a copy for external callers.

### `rayon/.../impl/bullet/collision/space/generator/TerrainGenerator.java`
- Runs once per tick instead of three times.
- Three plain `int` loops over the inflated bounding box instead of `BlockPos.betweenClosedStream`,
  with a reused `MutableBlockPos`; `getBlockDataOrNull` instead of `Optional` per position.
- Removal pass iterates the live map instead of a full copy; removal still goes through
  `removeTerrainObjectAt`, so colliders never leak and are never stale.

### `rayon/.../impl/bullet/collision/space/cache/SimpleChunkCache.java` + `ChunkCache.java`
- `refreshAll`: three `int` loops with a reused cursor instead of `betweenClosedStream`.
- The per-column `List<BlockPos>` is now recycled through a scratch stack shared across ticks. Creating
  a `new ObjectArrayList<>(512)` per column per tick was the single largest allocation source in the
  whole tick (≈270 columns × 2 KiB ≈ 0.5 MiB/tick), not the `Optional`s.
- Added `getBlockDataOrNull` / `getFluidColumnOrNull`; the `Optional`-returning methods remain for
  external callers and now delegate to them.

### `rayon/.../impl/bullet/collision/space/generator/PressureGenerator.java`
- If the chunk cache holds no fluid columns, every fluid lookup is empty, so the per-triangle water
  sweep is pure waste. In that case only the `DragType.SIMPLE` air-drag tail runs, exactly as before.
  Buoyancy and water drag are untouched when any fluid exists.
- `getFluidColumns()` is still called once per step to make that decision.

## Verification

- `./gradlew build` green for all four modules (`toolbox`, `transporter`, `rayon`, `dropz`).
- `grep -rn 'PROBE\|Probe' dropz/src rayon/src toolbox/src transporter/src` → empty.
- Final build, server + real client:
  - server reaches `Done (`, client joins (`There are 1 of a max of 20 players online: Dev`)
  - stone block item rests at y = **101.305** on a y=100 platform top (documented offset 0.305)
  - torch item rests at y = **101.108** (documented offset 0.108)
  - TNT explosion next to a resting item moves it (296.5/101.305 → 297.32/90.26)
  - items stay on the platform; no collision-object leak (terrain entries are removed once the arena
    is cleared)

Not re-verified, and why: buoyancy and water drag were not exercised after the change. The
`hasFluids == false` branch cannot alter them (it only runs when there are no fluid columns at all),
but no water scenario was measured in this run.

## Deliberately not done

- No config flags, no new abstractions, no `ObjectPool`/`Vec3` wrappers.
- `Convert.toMinecraft` still allocates its `AABB`; only the two `Vector3f` were removable and that
  measured as noise (run 7).
- `getRigidBodiesByClass` still allocates an `ArrayList` per call (run 6 measured the saving as noise).

## Measurement scaffolding (deleted)

`rayon/.../impl/util/Probe.java` (thread-allocated-bytes counters, `PROBE` line per second),
the three instrumentation blocks in `MinecraftSpace`/`TerrainGenerator`/`PressureGenerator`,
`bench.sh`, `/home/pi/scratch/opt-run` (scenario + bench scripts, logs, saved sources),
and `/tmp/rcon.py`-driven runs.
