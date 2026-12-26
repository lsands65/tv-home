"""
Checks art/list.txt, and asks the museum for the start of every picture: python3 art/check.py
With --page it also writes art/README.md, where the paintings can be looked at on GitHub.
"""

import re
import struct
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

HERE = Path(__file__).parent
DAY = re.compile(r"(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])")
LARGEST = 20 * 1024 * 1024  # As in Paintings.kt.
# Paintings.kt shows 24 a week: up to 12 of the season, and the rest for all year.
FEWEST_ALWAYS, FEWEST_SEASONAL = 18, 4


def read():
    seasons, pieces, wrong = {}, [], []
    for number, line in enumerate((HERE / "list.txt").read_text("utf-8").splitlines(), 1):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        words = line.split()
        if words[0] == "season":
            if len(words) == 4 and DAY.fullmatch(words[2]) and DAY.fullmatch(words[3]):
                seasons[words[1]] = f"{words[2]} to {words[3]}"
            else:
                wrong.append(f"line {number}: a season needs a name and two days: {line}")
            continue
        parts = [part.strip() for part in line.split("|")]
        if len(parts) not in (3, 4) or not parts[0].startswith("https://") or not parts[1] or not parts[2]:
            wrong.append(f"line {number}: this is not a painting: {line}")
            continue
        pieces.append((parts[0], parts[1], parts[2], parts[3].split() if len(parts) == 4 else []))
    for address, title, _, its in pieces:
        wrong += [f"{title}: there is no season {name}" for name in its if name not in seasons]
    addresses = [piece[0] for piece in pieces]
    wrong += [f"twice: {address}" for address in sorted({a for a in addresses if addresses.count(a) > 1})]
    if sum(not piece[3] for piece in pieces) < FEWEST_ALWAYS:
        wrong.append(f"fewer than {FEWEST_ALWAYS} paintings are for all year")
    for name in seasons:
        if sum(name in piece[3] for piece in pieces) < FEWEST_SEASONAL:
            wrong.append(f"fewer than {FEWEST_SEASONAL} paintings are for {name}")
    return seasons, pieces, wrong


def size_of(jpeg):
    """Width and height, from the start of a jpeg."""
    at = 2
    while at + 9 < len(jpeg) and jpeg[at] == 0xFF:
        kind, length = jpeg[at + 1], struct.unpack(">H", jpeg[at + 2:at + 4])[0]
        if 0xC0 <= kind <= 0xCF and kind not in (0xC4, 0xC8, 0xCC):
            height, width = struct.unpack(">HH", jpeg[at + 5:at + 9])
            return width, height
        at += 2 + length
    return None


def ask(address):
    """What is wrong with the picture, or None."""
    request = urllib.request.Request(address, headers={"Range": "bytes=0-262143", "User-Agent": "tv-home-art-check"})
    for attempt in range(3):
        try:
            with urllib.request.urlopen(request, timeout=30) as answer:
                start = answer.read(262144)
                whole = answer.headers.get("Content-Range", "").rpartition("/")[2] or answer.headers.get("Content-Length") or "0"
            break
        except (urllib.error.URLError, OSError) as e:
            if attempt == 2:
                return str(e)
            time.sleep(3)
    if not start.startswith(b"\xff\xd8\xff"):
        return "not a jpeg"
    if whole.isdigit() and int(whole) > LARGEST:
        return f"too large, {int(whole) >> 20} MB"
    size = size_of(start)
    if size is None:
        return None  # Its size comes later in the file.
    if size[0] < 1920 or size[0] < 1.24 * size[1]:
        return f"{size[0]}x{size[1]} is too small or too tall for a TV"
    return None


def page(seasons, pieces):
    out = ["# The paintings", "", "Written by `python3 art/check.py --page` from [list.txt](list.txt), so change that file and not this one.",
           "A TV cuts the top and bottom off to fill its screen."]
    groups = [("All year", None)] + [(f"{name.capitalize()}, {days}", name) for name, days in seasons.items()]
    for heading, name in groups:
        out += ["", f"## {heading}", ""]
        for address, title, artist, its in pieces:
            if (name in its) if name else not its:
                small = address.replace("_print.jpg", "_web.jpg")
                out.append(f'<a href="{address}"><img src="{small}" height="150" alt="{title}" title="{title}, {artist}"></a>')
    (HERE / "README.md").write_text("\n".join(out) + "\n", "utf-8")


def main():
    seasons, pieces, wrong = read()
    if "--page" in sys.argv:
        page(seasons, pieces)
    if "--offline" not in sys.argv:
        for address, title, _, _ in pieces:
            problem = ask(address)
            print("BAD" if problem else "ok ", title, problem or "", flush=True)
            if problem:
                wrong.append(f"{title}: {problem} ({address})")
    print(f"{len(pieces)} paintings, {len(wrong)} problems")
    for line in wrong:
        print("-", line)
    sys.exit(1 if wrong else 0)


if __name__ == "__main__":
    main()
