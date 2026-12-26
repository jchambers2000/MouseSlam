"""Generate the exact-version local Fog Guard from an authorized publisher ZIP.

No downloaded code or asset is included in this repository. The generated
override retains the upstream license and notice. Never run on a live server.
"""
import argparse
import hashlib
import json
from pathlib import Path
import zipfile

EXPECTED_SHA1 = "798dc63d31148ee2ad60f4fe87112fe059024e0e"
FUNCTION = "data/lunareclipse.watching/function/main/reload.mcfunction"
OLD = b"gamerule max_block_modifications 999999999\r\n"
NEW = b"# MouseSlam: retain the existing game rule.\r\n"


def generate(source: Path, output: Path) -> None:
    if hashlib.sha1(source.read_bytes()).hexdigest() != EXPECTED_SHA1:
        raise ValueError("Unexpected upstream ZIP: use the reviewed 1.11.4 release.")
    with zipfile.ZipFile(source) as upstream:
        original = upstream.read(FUNCTION)
        if original.count(OLD) != 1:
            raise ValueError("Expected exactly one matching gamerule assignment.")
        patched = original.replace(OLD, NEW, 1)
        license_text = upstream.read("LICENSE.md")
        metadata = {"pack": {"description": "MouseSlam rule guard / original by Lunar Eclipse Studios",
                             "min_format": 104, "max_format": 129}}
        notice = ("From The Fog 1.11.4 by Lunar Eclipse Studios\n"
                  "https://modrinth.com/datapack/from-the-fog/version/cYef6IaH\n"
                  "Modified reload function: disables the max_block_modifications assignment.\n"
                  "Adaptation under CC BY-NC-SA 4.0.\n")
        # Exclusive creation: never overwrite an existing archive or the input.
        with zipfile.ZipFile(output, "x", compression=zipfile.ZIP_DEFLATED) as guard:
            guard.writestr(FUNCTION, patched)
            guard.writestr("pack.mcmeta", json.dumps(metadata, indent=2))
            guard.writestr("LICENSE.md", license_text)
            guard.writestr("NOTICE.txt", notice)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    generate(args.source, args.output)
    print(f"Created {args.output}; verify the datapack order on the test server.")
