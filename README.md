# Car Race 3D — PK STUDY

Phase 1: the 3D foundation of the game. The app opens straight into a
full-screen landscape race scene rendered with real OpenGL ES 2.0.

## What is in Phase 1

- Real 3D scene (GLSurfaceView + custom GLES 2.0 renderer, no 2D illusion):
  sky and distance fog, grass, asphalt road, painted lane markings,
  guardrails, roadside trees, mountains and a primitive-built red sports car
  with wheels, glass, spoiler, lights and racing stripes.
- Third-person chase camera with subtle speed sway and engine-bob.
- Auto-drive demo: the car accelerates to a 150 km/h cruising speed; the road
  markings, guardrail posts and trees scroll past according to the actual
  distance travelled.
- Live HUD: speed gauge, race timer, distance, AUTO DRIVE status.
- Working pause flow: HUD pause button or the Back key pauses; the pause
  overlay's RESUME, RESTART and EXIT buttons all work.
- Full-screen immersive landscape activity, screen kept awake, cutout-safe
  HUD margins.
- Package `com.pkstudy.carrace`, minSdk 24, targetSdk 34, Java only.

Not included yet (future phases): steering, accelerator, brake, driving
physics, vehicle selection, camera modes, minimap, race modes, audio.

## Source layout

```
app/src/main/java/com/pkstudy/carrace/
  MainActivity.java      full-screen activity + lifecycle
  GameSurfaceView.java   GLSurfaceView setup
  GameRenderer.java      GLES 2.0 scene, camera, car, environment, fog
  GameWorld.java         speed / distance / timer / pause state
  HudView.java           canvas HUD + pause menu + touch handling
  Mesh.java              primitive mesh builders (box, plane, cone, cylinder, disc)
app/src/main/AndroidManifest.xml   landscape + GLES 2.0 requirement
legacy/2d-car-race/      previous 2D prototype, preserved but not compiled
```

## Build

The project is Gradle-ready, and can also be built on-device with the manual
toolchain in `build_apk.sh` (aapt2, javac, d8, apksigner):

```bash
bash build_apk.sh
```

The script expects `android.jar` at `../sdk/android-35/android.jar`, or set
`ANDROID_JAR=/path/to/android.jar`. Output: `CarRace.apk`, signed with the
project debug keystore.

## Verification status

Phase 1 was verified at build level: resources compile and link, Java compiles,
D8 dexing succeeds, the GLSL shaders pass `glslangValidator`, and the signed
APK passes `apksigner verify` with the expected package, landscape orientation
and GLES 2.0 feature. On-device gameplay testing is still pending.
