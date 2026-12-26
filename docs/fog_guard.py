
"""Generate MouseSlam Fog Guard V2 from the reviewed publisher ZIP."""
import argparse
import hashlib
import json
from pathlib import Path
import zipfile

EXPECTED_SHA1 = "798dc63d31148ee2ad60f4fe87112fe059024e0e"
ROOT = "data/lunareclipse.watching/function/"
RAY = ROOT + "block_events/detection/raycasting/"
FUNCTION = ROOT + "main/reload.mcfunction"


def generate(source: Path, output: Path) -> None:
    if hashlib.sha1(source.read_bytes()).hexdigest() != EXPECTED_SHA1:
        raise ValueError("Unexpected upstream ZIP.")

    with zipfile.ZipFile(source) as upstream:
        reload = upstream.read(FUNCTION)
        old = b"gamerule max_block_modifications 999999999\r\n"
        if reload.count(old) != 1:
            raise ValueError("Unexpected gamerule assignment.")
        reload = reload.replace(
            old, b"# MouseSlam: retain the existing game rule.\r\n"
        )

        lines = [
            line for line in
            upstream.read(RAY + "increment.mcfunction")
            .decode("utf-8").splitlines()
            if line.startswith("$")
        ]

        if len(lines) != 6 or "run return 1" not in lines[3]:
            raise ValueError("Unexpected raycasting function.")

        guard = "$execute unless block ~ ~ ~ $(block_tag) "
        score = "if score $(block_tag)_raycast watching.global_values "

        increment = "\n".join([
            "# Compatibility: avoid return in advancement-triggered raycasting.",
            *lines[:3],
            guard + score + "matches 10.. run scoreboard players reset "
            "$(block_tag)_raycast watching.global_values",
            guard + score + "matches 1..9 " +
            lines[5].removeprefix("$execute "),
            "",
        ])

        storage = [
            line for line in
            upstream.read(RAY + "store_location.mcfunction")
            .decode("utf-8").splitlines()
            if line.startswith("$")
        ]

        if len(storage) != 7 or "run return fail" not in storage[0]:
            raise ValueError("Unexpected storage function.")

        condition = storage[0].replace(
            "$execute if data", "$execute unless data", 1
        ).replace(
            "run return fail",
            'run function lunareclipse.watching:block_events/'
            'detection/raycasting/store_location_new '
            '{"block_tag":"$(block_tag)",x:$(x),y:$(y),'
            'z:$(z),yaw:$(yaw),pitch:$(pitch)}'
        )

        metadata = {
            "pack": {
                "description": "MouseSlam Fog Guard V2",
                "min_format": 104,
                "max_format": 129,
            }
        }

        notice = (
            "From The Fog 1.11.4 by Lunar Eclipse Studios\n"
            "https://modrinth.com/datapack/from-the-fog/version/cYef6IaH\n"
            "Modified reload and raycasting functions.\n"
            "Adaptation under CC BY-NC-SA 4.0.\n"
        )

        with zipfile.ZipFile(
            output, "x", compression=zipfile.ZIP_DEFLATED
        ) as out:
            out.writestr(FUNCTION, reload)
            out.writestr(RAY + "increment.mcfunction", increment)
            out.writestr(
                RAY + "store_location.mcfunction",
                "# Skip duplicate positions without using return.\n"
                + condition + "\n"
            )
            out.writestr(
                RAY + "store_location_new.mcfunction",
                "\n".join(storage[1:]) + "\n"
            )
            out.writestr("pack.mcmeta", json.dumps(metadata, indent=2))
            out.writestr("LICENSE.md", upstream.read("LICENSE.md"))
            out.writestr("NOTICE.txt", notice)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    generate(args.source, args.output)
    print(f"Created {args.output}")
