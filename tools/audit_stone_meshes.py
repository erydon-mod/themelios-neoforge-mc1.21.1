"""Trace every placed block and inventory model to a tested shell or a single box."""

from argparse import ArgumentParser
from collections import Counter
from functools import cache
import json
from pathlib import Path

NATIVE = Path(__file__).resolve().parents[1] / "src/main/resources/assets"
PARENTS = {
    "single": {"cube_all", "slab", "slab_top", "snow_block",
               *(f"snow_height{i}" for i in range(2, 16, 2))},
    "stairs": {"stairs", "outer_stairs", "inner_stairs"},
    "wall": {"template_wall_post", "template_wall_side", "template_wall_side_tall", "wall_inventory"},
}
EXPECTED = Counter(single=2250, stairs=294, wall=240, cornice_small=108,
                   cornice_large=108, cylinder_small=294, cylinder_large=294)


def references(node):
    if isinstance(node, list):
        for child in node:
            yield from references(child)
    elif isinstance(node, dict):
        if "model" in node:
            yield node["model"]
        else:
            for child in node.values():
                yield from references(child)


def audit(pack=None):
    """Review the effective model paths, including an optional unpacked Collection pack."""
    if pack is not None and not (pack / "assets").is_dir():
        raise ValueError(f"Expected unpacked resource pack at {pack}")

    def read(resource):
        source = NATIVE / resource
        if pack is not None and (override := pack / "assets" / resource).is_file():
            # Only texture mappings may change without another geometry review.
            incoming = json.loads(override.read_bytes())
            outgoing = json.loads(source.read_bytes()) if source.is_file() else {}
            def geometry(obj):
                return {key: value for key, value in obj.items() if key != "textures"}

            if geometry(incoming) != geometry(outgoing):
                raise ValueError(f"Review replacement geometry in {override}")
            return incoming
        return json.loads(source.read_bytes())

    @cache
    def resolve(model):
        namespace, path = model.split(":")
        resource = f"{namespace}/models/{path}.json"
        if namespace == "minecraft":
            if pack is not None and (pack / "assets" / resource).is_file():
                raise ValueError(f"Review replacement Minecraft parent {resource}")
            for kind, names in PARENTS.items():
                if path.startswith("block/") and path.removeprefix("block/") in names:
                    return kind
            raise ValueError(f"Unreviewed Minecraft parent {model}")
        data = read(resource)
        if "elements" not in data:
            return resolve(data["parent"])
        if len(data["elements"]) == 1:
            return "single"
        for group in ("cylinder", "cornice"):
            for size in ("small", "large"):
                name = f"{group}_{size}"
                if model == f"erydon:block/{group}/{name}":
                    return name
        raise ValueError(f"Unreviewed composite model {model}")

    counts = Counter()
    for state in sorted((NATIVE / "themelios/blockstates").glob("*.json")):
        kind = next((suffix for suffix in EXPECTED if state.stem.endswith("_" + suffix)), "single")
        refs = set(references(read(state.relative_to(NATIVE))))
        if not refs:
            raise ValueError(f"No model for {state.name}")
        refs.add(f"themelios:item/{state.stem}")
        for model in refs:
            if resolve(model) != kind:
                raise ValueError(f"Unexpected {resolve(model)} geometry for {state.name} via {model}")
        counts[kind] += 1
    if counts != EXPECTED:
        raise ValueError(f"Review catalogue counts {counts}")
    return counts


if __name__ == "__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("packs", nargs="*", type=Path, help="Unpacked Collection pack directories")
    for pack in [None, *parser.parse_args().packs]:
        counts = audit(pack)
        print(pack or "Native", sum(counts.values()), dict(sorted(counts.items())))
