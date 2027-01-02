# ERYDON Themelios for NeoForge 1.21.1

![ERYDON Themelios animated logo](docs/branding/themelios-logo.gif)

ERYDON Themelios provides ERYDON's compact catalogue of basic architectural shapes
for Minecraft 1.21.1.

Use compat3 builds of all installed family mods. If you use a Collection
resource pack, choose its compat3 release too.
Themelios reads connected texture rules only from
`assets/minecraft/synapheia/themelios/`. For custom packs move just the
`.properties` files from `assets/minecraft/optifine/ctm/themelios/`, keeping
their relative paths. Keep images and atlas entries at their existing paths.
Reload with F3+T after changing packs.

The inventory and Axiom item palette centre each shape across stone finishes.
Thin slices stand upright and cornices show the moulding.

In Creative, aim at stonework and press **J** to preview its available settings.
Adjust thickness, face or orientation and choose **Apply**. Waterlogging stays
on the debug stick. Use the matching piece on the exposed face to thicken a
layer. Sneak to place a separate piece.

Version 1.8.0 uses native 16x textures. The unified ERYDON Collection 32x and
64x resource packs support ERYDON Themelios, ERYDON, and Daedalon together.
Connected textures are rendered by the built-in Synapheia engine; Continuity
is neither required nor bundled.

Use Java 21, NeoForge 21.1.269 and Forgified Fabric API
0.116.15+2.3.6+1.21.1 for Minecraft 1.21.1. Themelios registers natively
with NeoForge, including all 861 permanent aliases in both registries.
The renderer and networking hooks use Forgified Fabric API. Connector is
unnecessary. With Lithotheca installed, press L in Creative to browse blocks.
Compatibility with REI, JEI, EMI, Sodium and Iris is optional.

Version 1.7.0 introduced the 648 Tiled blocks from Themelios for Minecraft 1.20.1
to this target. Search for `tile` or `grout` to find the 12 shapes in 27 stones,
each in standard and aged finishes. Older 1.21.1 versions lack these blocks.

**Changed in 1.7.1**

Open the Themelios settings from NeoForge’s Mods screen to see
the animated plaque. If there is too little room or the artwork is missing,
the header shows the mod name as text.

This repository is source-available under Oliver's restricted licence. It is
not open-source software; see `LICENSE`. Source build-tool licences and
attributions are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
Publishing this source does not change those licence terms.

This port uses the combined repository’s [Fabric 1.21.1 branch](https://github.com/erydon-mod/themelios-fabric-mc1.20.1-and-1.21.1/tree/codex/fabric-1.21.1) as its base.

## Development checks

See [Stone meshes](docs/STONE_MESHES.md) for coverage, resource-pack behaviour
and the geometry checks.

Use Java 21 and Python 3.11 or newer to run source validation without packaging a JAR:

```text
python -m pip install Pillow
bash ./gradlew --no-daemon check
bash ./gradlew --no-daemon runGameTest
```

The catalogue, search terms and help text support English, German, Spanish,
French and Japanese.

`check` verifies the catalogue, translations, loot resources, ID aliases,
inventory previews and texture packaging. Plain and patterned previews match
their native connected-texture artwork; composed metal-inlay previews retain
their dedicated artwork. `runGameTest` tests real server loot in an isolated
`build/gametest` world. It covers stacked quantities, a data-pack override, its removal,
and dry and wet joins. The test mod is separate from
production sources and does not open player saves.

On Windows PowerShell, use `.\gradlew.bat` instead of `bash ./gradlew`.
GitHub Actions runs these same source and server checks without packaging a JAR.
To build the release JAR after validation, run:

```text
bash ./gradlew --no-daemon jar
```

The output is
`build/libs/themelios-neoforge-mc1.21.1-compat3-1.8.0.jar`.
