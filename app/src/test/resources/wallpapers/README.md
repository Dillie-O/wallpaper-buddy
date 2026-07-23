# Crop-suggestion test fixtures

Real wallpaper images used by `SmartCropRealImageTest` to calibrate and
regression-test the crop suggestion against actual pixels (decoded on the JVM
via `javax.imageio.ImageIO`).

Expected files (any of `.jpg` / `.png`):

| File        | What it exercises                                            | Expected crop |
|-------------|--------------------------------------------------------------|---------------|
| `totoro`    | large smooth hero subject vs. busy background (color-contrast)| center / off-center on the Totoro + kids cluster |
| `nausicaa`  | subject pinned to the far edge over empty background         | hard right    |
| `alita`     | high-contrast subject on one side (edge-salient)             | left          |
| `castle`    | subject cluster off to one side                              | off-center    |

Add more hard cases here over time; each becomes a permanent regression guard.
