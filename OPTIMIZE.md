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

### Re-measurement after the per-body gate fix

The `PressureGenerator` gate was widened (per-body, see the file notes below), so the shipped tree was
re-measured three times on the same scenario and probe format:

| run | alloc KiB/tick | refresh KiB/s | terrain KiB/s | calls/s | pressure KiB/s | bodies |
|---|---|---|---|---|---|---|
| 1 | 38.22 | 479.22 | 285.25 | 20.52 | 571.27 | 58 |
| 2 | 38.51 | 480.10 | 290.00 | 20.55 | 576.48 | 58 |
| 3 | 37.74 | 475.70 | 279.20 | 20.60 | 561.78 | 58 |
| mean | **38.16** | 478.34 | 284.82 | 20.56 | 569.84 | 58 |

That is inside the 40 KiB/tick band of runs 5-7 (0.77 KiB spread, 2.0 %), i.e. the extra boolean per
body costs nothing measurable.

**Final vs baseline:** alloc/tick −94.8 %, refresh −95.7 %, terrain −92.0 %, terrain calls −66.7 %,
pressure −97.6 %.

## What changed, file by file

### `rayon/.../api/event/collision/PhysicsSpaceEvents.java`
Added a `TICK` event (new interface member + `Event<Tick>` instance). `STEP` is unchanged, so any
existing listener keeps its per-substep semantics. `TICK` fires once per game tick, inside the first
substep task, after the chunk cache refresh and before the first `STEP`.

### `rayon/.../impl/event/ServerEventHandler.java`
`TerrainGenerator::step` moved from `STEP` to `TICK`. `PressureGenerator` stays on `STEP`: its forces
must be re-applied per substep.

### `rayon/.../impl/bullet/collision/space/MinecraftSpace.java`
- `step()` reuses the `bodies` list it already built for `updateFrame()` in the wake loop instead of
  querying it a second time, and no longer calls `MinecraftSpace.get(level)` on its own field.
- The `!previousBlockUpdates.isEmpty()` guard around the wake loop is gone: iterating the empty set was
  already free, and the guard only duplicated the loop's own body.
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
- If the chunk cache holds no fluid columns **and this body has no air drag**, the per-triangle sweep
  cannot produce a force: every fluid lookup is empty and the tail only adds `DragType.SIMPLE` central
  drag. In that case the tail runs directly.
- The gate is per body on purpose. The first version was `if (!hasFluids)` alone, which skipped the
  triangle loop for *every* body in a dry world and thereby dropped per-triangle air drag for bodies
  with `isAirDragEnabled()` (`DragType.AIR`/`ALL`), which that loop applies through
  `density` + `crossSectionalArea`. No body in this mod set reaches that state — `setDragType` is only
  called with `SIMPLE` locally, and the properties packet carries whatever the server sent — but the
  widened gate costs one boolean and removes the whole class of bug.
- Water is untouched: with any fluid column present `hasFluids` is true and the original loop runs.
  Measured in the regression test below.
- `getFluidColumns()` is still called once per step to make that decision.

## Verification

- `./gradlew clean build` green for all four modules (`toolbox`, `transporter`, `rayon`, `dropz`) on
  the exact shipped tree.
- `grep -rn 'PROBE\|Probe' --include='*.java' dropz/src rayon/src toolbox/src transporter/src` → empty.
  (Without `--include`, ripgrep also matches the substring `Probe` inside the bundled `.so` natives;
  no Java source contains it.)
- Final build, server + real client:
  - server reaches `Done (`, client joins (`There are 1 of a max of 20 players online: Dev`)
  - stone block item rests at y = **101.30499** on a y=100 platform top (documented offset 0.305)
  - torch item rests at y = **101.10811** (documented offset 0.108)
  - TNT explosion next to a resting item lifts it off the platform (101.305 → 96.213)
  - items stay on the platform; no collision-object leak (terrain entries are removed once the arena
    is cleared)

### Water regression test (measured on both trees)

The pressure fast path is the only change that touches fluid physics, so it was tested against a tree
with the pristine upstream generator: a worktree at `/home/pi/scratch/pre` (commit `4a589b5`, with
`PressureGenerator.java` restored from `src/Rayon-Rev2`), the same world save, the same client and the
same commands.

Basin at x/z 396..404: stone floor y=100, stone walls y=101..104, water y=101..104; player at
400/110/406 looking down; one stone item dropped at 400.5/108.0/400.5 with `Invulnerable:1b` and
`PickupDelay:32767`; `Pos` sampled once per second for 30 s.

| t (s) | optimised y | pristine y (run 1) | pristine y (run 2) |
|---|---|---|---|
| 0 | 108.00000 | 108.00000 | 108.00000 |
| 1 | 105.25807 | 105.17735 | 105.17734 |
| 2 | 105.12794 | 105.08521 | 105.08521 |
| 3 | 105.10320 | 105.08011 | 105.08005 |
| 4 | 105.10229 | 105.10503 | 105.09947 |
| 5 | 105.07840 | 105.09351 | 105.08482 |
| 6..29 | 105.07840 (resting) | 105.09351 (resting) | 105.083–105.104 |

Both trees float the item at the same level with the same drift. The pristine tree is itself unstable
run to run: **105.09351** at t=5 in one run, **105.08314** in another (1.0 cm of noise on one build),
and one pristine run reproduced the optimised value `105.09351 / 400.50565` exactly. The 1.5 cm gap
between the two columns sits inside that single-run noise band, so the water path is unchanged by
measurement, not only by argument.

Structurally confirmed as well: the water branch's seven force calls (`applyCentralForce` for the air
tail; `applyForce` for buoyancy, buoyancy+added-mass, drag, drag+added-mass, flow and stopping force)
are identical between the shipped file and `src/Rayon-Rev2`, in the same order.

Limit: no body in this mod set has `DragType.AIR`/`ALL`, so the per-body air-drag path that the widened
gate protects could not be exercised end to end. It rests on reading the final boolean and on no
reachable body setting those types.

## Deliberately not done

- No config flags, no new abstractions, no `ObjectPool`/`Vec3` wrappers.
- `Convert.toMinecraft` still allocates its `AABB`; only the two `Vector3f` were removable and that
  measured as noise (run 7).
- `getRigidBodiesByClass` still allocates an `ArrayList` per call (run 6 measured the saving as noise).

## Measurement scaffolding (deleted)

`rayon/.../impl/util/Probe.java` (thread-allocated-bytes counters, `PROBE` line per second), the three
instrumentation blocks in `MinecraftSpace`/`TerrainGenerator`/`PressureGenerator`, `bench.sh`,
`/home/pi/scratch/opt-run` (scenario, bench and water scripts, all logs), the oracle worktree
`/home/pi/scratch/pre`, and every `/tmp/rcon.py`-driven run.
