# dropz-neoforge

A work-in-progress NeoForge 1.21.1 port of the Lazurite physics stack, split into
four Gradle modules:

| Module | Role |
|---|---|
| `rayon` | Physics engine: Minecraft worlds backed by a [libbulletjme](https://github.com/stephengold/Libbulletjme) 21.2.1 rigid-body world |
| `transporter` | Client-to-server transfer of model geometry, so the server can build colliders the client actually renders |
| `toolbox` | Shared event and network layer |
| `dropz` | Dropped-item physics: items are rigid bodies instead of floating point entities |

Upstream projects (both MIT): [LazuriteMC/Rayon](https://github.com/LazuriteMC/Rayon)
and [LazuriteMC/Dropz](https://github.com/LazuriteMC/Dropz).

## Status

An honest snapshot, not a release. Verified so far:

- Dedicated server boots on NeoForge 1.21.1.
- Client boots and joins the dedicated server.
- Item physics works on libbulletjme 21.2.1: resting heights settle on the block
  surface (stone item 101.305 on a y=100 platform, torch 101.108), colliders are
  derived from the block/item model geometry rather than a hardcoded box, and
  explosion impulses move bodies correctly.
- The physics tick is optimised, measured against a three-run baseline with a noise
  floor: allocation 738.02 → 38.16 KiB/tick (−94.8 %), chunk-cache refresh
  11181 → 478 KiB/s (−95.7 %), terrain 3579 → 285 KiB/s (−92.0 %), terrain calls
  61.7 → 20.6/s (−66.7 %), pressure 23919 → 570 KiB/s (−97.6 %). Two further
  candidates were thrown away because they measured inside the noise floor. The
  scenario, the noise floor, the full run log including the discards, the
  re-measurement, and the file-by-file changes are in [OPTIMIZE.md](OPTIMIZE.md).

**Not verified:**

- Two or more clients connected at once.
- Singleplayer with the integrated server (only the dedicated server path is exercised).
- Bodies using `DragType.AIR`/`ALL` are not exercised end to end: no body in this mod
  set reaches that state, so the per-body air-drag path in `PressureGenerator` is
  protected by the gate but untested. Water buoyancy and drag were regression-tested
  against a tree at `4a589b5` and match within that tree's own run-to-run noise.

## Building

Requires JDK 21.

```
./gradlew build
```

NeoForge is pinned to `21.1.209` and ModDevGradle to `2.0.149` in `gradle.properties`.

`src/` is not tracked: it holds read-only reference clones of the upstream projects
for comparison while porting.

## License

MIT, see [LICENSE](LICENSE). The upstream copyright notices are preserved; the port
and its changes are not part of the upstream releases.
