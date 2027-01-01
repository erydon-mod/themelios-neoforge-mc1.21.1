# Stone meshes

Themelios builds the visible surface before Synapheia applies repeat textures and grout. No depth offsets, extra render passes or new model files are needed. Both the source models and the collision shapes remain in place.

| Shape | Placed block IDs | Treatment |
| --- | ---: | --- |
| Blocks, layers, slices, posts and slabs | 2,250 | Each variant already uses one box. Keep its baked model. |
| Cylinders | 588 | Weld the 16 outside edges to the same ring as both cap fans. Drop the 16 internal walls. |
| Stairs | 294 | Cut the covered tread and riser areas. Merge adjacent rectangles. |
| Walls | 240 | Combine the active post and arms, including mixed low and tall arms. Fit the inventory model separately. |
| Cornices | 216 | Combine the courses and perpendicular runs. Trim shared surfaces between neighbouring matching cornices. |

## How it works

`StoneShell` stores the signatures of the stock rectangles after rotation, inversion and multipart selection. For each box face, it subtracts the area covered by the other volumes. Where two volumes end on the same plane, the earlier box owns the shared area. The remaining rectangles use exact coordinates in sixteenths of a block. Splitting at block boundaries keeps overhangs in their correct repeat-texture cells. Neighbour culling applies only to surfaces inside the owning block and on its boundary.

`StoneMeshModel.Loader` matches the baked geometry and culling rules. It reuses the resolved sprite, particle, ambient occlusion and display transforms. Multipart models are fitted on first use for each block state. During world rendering through Forgified Fabric API each cornice considers eight horizontal neighbours of the same block type with the same resolved sprite and a matching stock profile. Earlier world X, then Z, owns shared areas. The last 16 neighbourhoods per used state are cached. Tools without world context get the isolated mesh. Different materials and third-party shapes may still overlap across blocks.

A replacement with unfamiliar geometry, mixed sprites, tint, nonstandard shading or changed culling keeps its original model. The stock rectangular profiles use Synapheia’s world projection, including on packs that only alter face UVs. The cylinder keeps each outer strip’s own UVs. The cap fans use a single projection across the entire ring. Texture-only packs can change the resolved sprite without changing the mesh.

The cylinder goes from 48 to 32 quads. A straight cornice goes from 36 to 40 rectangles after splitting at texture cells because the exposed undersides wrap around narrower courses. Removing overlapping surface area can cost additional quads. Measure frame times in the intended scene before drawing performance conclusions.

## Verification

Gradle `check` and CI run the read-only native audit through `auditStoneMeshes`. For extra pack checks, pass unpacked pack directories to the Python command below. Never resolve overlap by changing depth. Keep one exposed surface at a join and preserve the original material projection. If a replacement cannot be fitted safely, report the exact path and keep its geometry unchanged.

```sh
python -B tools/audit_stone_meshes.py
bash ./gradlew test --tests '*StoneShellTest' --tests '*StoneMeshModelTest' --tests '*CylinderCapGeometryTest'
```

The audit follows the placed and inventory references for all 3,588 blocks. The tests bake the Minecraft and Themelios source geometry, check 201 rectangle signatures and compare every visible unit square to the occupied volume. They also check 512 pairs of cornice profiles, cylinder joins at 16×, 32× and 64×, UV bounds and replacement fallbacks.

For a client check, render small and large cornices as a straight run and a corner across a chunk boundary. Place mixed-height wall arms, upright and inverted inner stairs, and stacked cylinders alongside them. Inspect from below, above and along the surface, then remove a neighbour and reload each pack. Compare grout alignment, texture continuity and shadows with shaders off and on.
