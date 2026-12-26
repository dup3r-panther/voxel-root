#!/usr/bin/env python3
"""unxz.py IN.xz OUT - decompress a .xz file (stdlib only)."""
import lzma
import sys


def main() -> int:
    if len(sys.argv) != 3:
        print("usage: unxz.py IN.xz OUT", file=sys.stderr)
        return 2
    with open(sys.argv[1], "rb") as f:
        data = lzma.decompress(f.read())
    with open(sys.argv[2], "wb") as f:
        f.write(data)
    print(f"unxz: {sys.argv[1]} -> {sys.argv[2]} ({len(data)} bytes)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
