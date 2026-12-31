"""Merges prediction JSON shards into one file for score.py.

Usage: python merge.py out.json shard1.json shard2.json ...
Each shard has {"tool": ..., "cases": {...}}. The merged tool name is not used by
score.py; pass --tool NAME there.
"""
import json
import sys


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return
    out = sys.argv[1]
    cases = {}
    for path in sys.argv[2:]:
        with open(path, encoding="utf-8") as f:
            cases.update(json.load(f)["cases"])
    with open(out, "w", encoding="utf-8") as f:
        json.dump({"tool": "merged", "cases": cases}, f)
    print("merged %d cases to %s" % (len(cases), out))


if __name__ == "__main__":
    main()
