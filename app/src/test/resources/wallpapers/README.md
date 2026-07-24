# Crop-suggestion test fixtures

Real wallpaper images used by `SmartCropRealImageTest` to calibrate and
regression-test the crop suggestion against actual pixels.

Each case ships as **two files**:

- `*.jpg` / `*.png` — the human-readable source image (reference + regeneration input).
- `*.bin` — a pre-decoded raw ARGB dump the test actually reads.

## Why the `.bin` dumps

The test can't decode the source images itself. Android's `android.jar` shadows
the JDK on the unit-test classpath and omits `java.awt` / `javax.imageio`, so an
`ImageIO.read(...)` call doesn't even compile in this module. Instead the images
are decoded **offline** into raw pixels that the test reads back with plain
`java.io` (which *is* available). The dump also bakes in the same downscale the
device performs (`EnergyAnalyzer`'s `inSampleSize` choice + box-average), so the
energy grid the test sees matches production.

Dump format (big-endian `DataOutputStream`): `int origW, int origH, int w, int h`,
then `w*h` ARGB ints.

## Regenerating the `.bin` files

Run the offline generator (`tools/GenFixtures.java`, not part of the build)
whenever the downscale logic or `MAX_DIM` changes:

```
javac -d /tmp tools/GenFixtures.java
java -cp /tmp GenFixtures app/src/test/resources/wallpapers
```

It mirrors `EnergyAnalyzer.MAX_DIM` and the box-average downscale exactly.

## Cases

| Case       | What it exercises                                            | Expected crop |
|------------|--------------------------------------------------------------|---------------|
| `totoro`   | large smooth hero subject vs. busy background                | center on the Totoro + kids cluster |
| `nausicaa` | subject pinned to the far edge over empty background         | hard right    |
| `alita`    | high-contrast subject on one side (edge-salient)             | left          |
| `castle`   | subject cluster off to one side                              | off-center    |

Add more hard cases here over time; each becomes a permanent regression guard.
