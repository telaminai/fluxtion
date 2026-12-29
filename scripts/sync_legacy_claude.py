"""Keep the retained raw assistant entry point identical to the built site text."""
from pathlib import Path
import argparse

ROOT = Path(__file__).resolve().parents[1]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--site', default='site')
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument('--check', action='store_true')
    mode.add_argument('--write', action='store_true')
    args = parser.parse_args()
    source = ROOT / args.site / 'claude.txt'
    target = ROOT / 'docs/claude.txt'
    if not source.is_file():
        parser.exit(1, 'Build the public site first: mkdocs build --strict\n')
    rendered = source.read_bytes()
    if args.write:
        target.write_bytes(rendered)
        print('Updated docs/claude.txt from the built site.')
        return 0
    if not target.is_file() or target.read_bytes() != rendered:
        parser.exit(1, 'docs/claude.txt differs from the built site. Run python scripts/sync_legacy_claude.py --write and commit the update.\n')
    print('docs/claude.txt is byte-identical to the built site.')
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
