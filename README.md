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
  surface, colliders are derived from the block/item model geometry rather than a
  hardcoded box, and explosion impulses move bodies correctly.

**Not verified:**

- Two or more clients connected at once.
- Singleplayer with the integrated server (only the dedicated server path is exercised).

Optimisations to the tick path are in flight, so expect the physics code to change
under you between commits. `bench.sh` and `rayon/src/main/java/dev/lazurite/rayon/impl/util/Probe.java`
are temporary measurement scaffolding for that work and will be deleted with it.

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
