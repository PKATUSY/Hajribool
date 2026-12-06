# Car Race 3D — PK STUDY

A complete Android arcade racing game built in Java with a real OpenGL ES 2.0
renderer. Landscape, full-screen and designed for phones and tablets, with a
3D showroom menu, a coastal island circuit, three race modes, a garage,
touch and tilt steering, three cameras, live race HUD and synthesized audio.

No ads, no analytics and no internet permission: everything runs offline.

## Game features

- **Coastal island circuit** — a smooth 992 m closed loop generated from a
  polar spline, with asphalt, lane markings, kerbs, guardrails, trees,
  mountains, a beach and ocean, baked into a batched world VBO.
- **Four vehicles** — Falcon GT (supercar), Vortex X (hypercar), Blaze RS
  (muscle car) and Raptor 900 (superbike), each with its own colour scheme,
  proportions and handling stats.
- **Three drivers** — Arjun, Meera and Kabir, each with a distinct suit and
  helmet colour shown in the showroom.
- **Three race modes**
  - Quick Race: 3 laps against three AI rivals, live position and lap timing.
  - Time Trial: 3 laps alone against the clock.
  - Free Drive: open-ended driving around the island.
- **Arcade driving model** — throttle, brake/reverse, progressive
  speed-sensitive steering, grip, engine braking, barrier scraping and AI
  collisions, dust, sparks, tyre smoke, nitro flames and camera shake.
- **Nitro and horn** — hold nitro for a 22% top-speed boost with a blue flame;
  the horn button plays a synthesized horn and the engine note changes.
- **Three cameras** — stable chase, hood and cinematic drone, switchable from
  the HUD or Settings and remembered between sessions. The chase camera no
  longer rolls or swings while steering, and its height is adjustable.
- **Touch controls** — a draggable steering wheel plus gas, brake, nitro and
  horn buttons; multi-touch works, so you can steer and accelerate together.
- **Tilt steering** — ON by default; tilt the phone left/right or up/down to
  steer. Toggle it from the HUD or Settings, and use the FLIP chip if the
  direction feels inverted. The neutral angle is calibrated at the start of
  the countdown and re-learned after screen rotation.
- **Race HUD** — speed dial, gear, lap counter, timer, best lap, mini-map,
  live positions, nitro bar, countdown lights, crash feedback and toasts.
- **Pause and results** — resume, restart, reset the car onto the track, sound
  toggle, exit to menu; results show position, total time, best lap, top
  speed, a full classification table and a NEW BEST badge.
- **Garage and records** — vehicle, driver, camera and sound choices persist;
  best laps are stored per mode and can be cleared from Settings.
- **Cutout-safe UI** — menus and the race HUD reserve safe insets around
  display cutouts; overlays stay centred and clear of the screen edges.

## Controls

| Control | Action |
| --- | --- |
| Steering wheel | Drag left/right around the wheel |
| Phone tilt | Tilt left/right or up/down to steer (ON by default) |
| TILT button | Toggle tilt steering during a race |
| FLIP chip | Invert tilt direction in Settings |
| GAS / BRAKE | Hold to accelerate / brake or reverse |
| NITRO | Hold for a speed boost while the nitro bar lasts |
| HORN | Tap to sound the horn |
| Camera button | Cycle chase → hood → drone |
| Height ▲ / ▼ | Raise or lower the camera; the chosen height is remembered |
| Pause button / Back | Pause the race |
| Settings | Sound, tilt steering and camera preference |

On the pause overlay, **Back** resumes the race. On the menu, **Back** opens
or cancels the exit confirmation.

## Source layout

```
app/src/main/java/com/pkstudy/carrace/
  MainActivity.java      Activity shell, menu/HUD/race transitions, tilt sensor
  GameSurfaceView.java   GLSurfaceView with an ES 2.0 context
  GameRenderer.java      Renderer: world, vehicles, showroom, cameras, effects
  GameSession.java       Physics, AI, laps, positions, collisions, particles
  Track.java             Circuit geometry, scenery and world-mesh builder
  WorldMesh.java         Batched static vertex-coloured VBO
  Mesh.java              Primitive meshes (box, plane, cylinder, sphere, disc)
  VehicleSpec.java       Vehicle definitions and AI vehicle selection
  DriverSpec.java        Driver profiles
  GamePrefs.java         SharedPreferences for garage, settings and records
  SoundManager.java      SoundPool engine loop and one-shot effects
  MenuView.java          Showroom menu, mode select, garage, settings, exit
  HudView.java           Race HUD, touch controls, pause and results overlays
  UiKit.java             Shared Canvas styling, fonts and widgets
  GameWorld.java         Unused Phase 1 state holder (kept for reference)
app/src/main/res/raw/     Synthesized WAV effects and seamless engine loop
legacy/2d-car-race/      Previous 2D prototype, preserved but not compiled
sim/                     Offline track/physics/AI simulation (developer tool)
```

## Build

The project is Gradle-ready (Android Gradle Plugin 8.2.2, compileSdk 34) and
also builds on-device without Gradle using the manual toolchain:

```bash
bash build_apk.sh
```

The script expects `android.jar` at `../sdk/android-35/android.jar`; set
`ANDROID_JAR=/path/to/android.jar` to override. It compiles resources with
`aapt2`, Java with `javac`, dexes with `d8`, packages with `zip` and signs
with `apksigner`. Output: `CarRace.apk`, signed with
`keystore/debug.keystore`. Keep that keystore to preserve update signatures.

## Offline verification

The simulation can be compiled and run on the host JVM:

```bash
javac -source 8 -target 8 -Xlint:-options \
  -cp ../sdk/android-35/android.jar -d sim/classes \
  app/src/main/java/com/pkstudy/carrace/{Track,WorldMesh,Mesh,VehicleSpec,DriverSpec,GameSession}.java \
  sim/com/pkstudy/carrace/SimMain.java
java -cp sim/classes com.pkstudy.carrace.SimMain
```

It exercises every vehicle and all three modes and reports lap times, final
positions, speed and collisions. The current build also passes resource
linking, Java compilation, D8 dexing, GLSL validation and APK signature
verification. On-device installation and gameplay testing are still pending.

## App details

- App name: **Car Race**
- Package: `com.pkstudy.carrace`
- Version: 2.5 (versionCode 8)
- minSdk 24, targetSdk 34
- Android landscape, full-screen, OpenGL ES 2.0 required
- No network, storage or location permissions
