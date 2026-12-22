# Aurora Engine — Starfall: Helios Reach

Aurora is an Android-first Java/LibGDX game engine with a modern HDR deferred PBR renderer, built for the
first-person space RPG vertical slice **Starfall: Helios Reach** (a Starfield-inspired frontier adventure on
the alien world Vesper and in low orbit above it).

> Work in progress — this README is expanded in the documentation milestone (v0.1.0).

## Build

```bash
./gradlew build                     # unit tests + jars
./gradlew :android:assembleDebug    # Android APK (needs Android SDK, see local.properties)
./gradlew :desktop:installDist      # desktop distribution
./gradlew generateAssets            # regenerate procedural textures/models into assets/generated
```

`local.properties` (git-ignored) points at the local Android SDK; `gradle.properties` sets the
aapt2 override used on ARM build hosts.
