
"""Update an authorized MouseSlam compatibility overlay."""
import argparse
import hashlib
import json
from pathlib import Path
import zipfile

INCENDIUM_SHA1 = "c11ff8d99619acf16c09d24c2f361b1e3fa98e3d"
GOLD_MODEL = "assets/minecraft/items/gold_ingot.json"


def generate(incendium: Path, overlay: Path, output: Path):
    if hashlib.sha1(incendium.read_bytes()).hexdigest() != INCENDIUM_SHA1:
        raise ValueError("Unexpected Incendium archive.")

    with zipfile.ZipFile(incendium) as source:
        model = json.loads(source.read(GOLD_MODEL))

    fallback = model["model"]["fallback"]

    if fallback["model"] != "minecraft:item/netherite_scrap":
        raise ValueError("Expected incorrect gold ingot fallback.")

    fallback["model"] = "minecraft:item/gold_ingot"

    with zipfile.ZipFile(overlay) as original:
        if GOLD_MODEL in original.namelist():
            raise ValueError("Overlay already contains a gold ingot model.")

        with zipfile.ZipFile(
            output, "x", compression=zipfile.ZIP_DEFLATED
        ) as patched:
            for entry in original.infolist():
                patched.writestr(entry, original.read(entry))

            patched.writestr(
                GOLD_MODEL, json.dumps(model, indent=2) + "\n"
            )

    print(f"Created {output}")
    print("SHA1:", hashlib.sha1(output.read_bytes()).hexdigest())


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("incendium", type=Path)
    parser.add_argument("overlay", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    generate(args.incendium, args.overlay, args.output)
