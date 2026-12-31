"""Check and copy the curated assistant guide; update only its full-text size."""
from pathlib import Path
import argparse
import json
import re

ROOT = Path(__file__).resolve().parents[1]
MAX_GUIDE_BYTES = 60_000
FULL_TEXT_URL = 'https://telaminai.github.io/fluxtion/claude-full.txt'
FULL_TEXT_HEADER = 'Fluxtion documentation — generated from canonical rendered pages\n'.encode('utf-8')
POINTER = re.compile(r'^Full site text: ' + re.escape(FULL_TEXT_URL) + r' \(([\d,]+) bytes\)\.$', re.M)
FORBIDDEN_CLAIMS = ('byte-identical output', 'Microsecond-bounded', 'zero allocation',
                    'cannot introduce non-determinism', 'safety-critical',
                    'Every node activation is captured')


def validate_guide(data, headings):
    if len(data) > MAX_GUIDE_BYTES:
        raise ValueError(f'Curated claude.txt is {len(data)} bytes; maximum is {MAX_GUIDE_BYTES}.')
    actual = re.findall(r'^#{1,6} .+$', data.decode('utf-8'), re.M)
    if actual != headings:
        raise ValueError('Curated claude.txt headings differ from the retained authoring guide.')
    text = data.decode('utf-8')
    for claim in FORBIDDEN_CLAIMS:
        if claim.casefold() in text.casefold():
            raise ValueError('Unsupported claim in curated claude.txt: ' + claim)
    sizes = POINTER.findall(text)
    if len(sizes) != 1 or int(sizes[0].replace(',', '')) <= 0:
        raise ValueError('Curated claude.txt needs one full-text pointer with a positive byte count.')


def with_full_text_size(data, full_text):
    text = data.decode('utf-8')
    if len(POINTER.findall(text)) != 1:
        raise ValueError('Curated claude.txt must have exactly one full-site-text pointer.')
    line = f'Full site text: {FULL_TEXT_URL} ({len(full_text):,} bytes).'
    return POINTER.sub(lambda match: line, text).encode('utf-8')


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--site', default='site')
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument('--check', action='store_true')
    mode.add_argument('--write', action='store_true')
    args = parser.parse_args(argv)
    source = ROOT / 'docs/claude.txt'
    site = ROOT / args.site
    target = site / 'claude.txt'
    full = site / 'claude-full.txt'
    try:
        headings = json.loads((ROOT / 'assistant-guide-headings.json').read_text())['required_headings']
        curated, full_text = source.read_bytes(), full.read_bytes()
        if not args.write:
            validate_guide(curated, headings)
        if not full_text.startswith(FULL_TEXT_HEADER):
            raise ValueError('claude-full.txt is not the generated full-site text.')
        updated = with_full_text_size(curated, full_text)
        validate_guide(updated, headings)
        if args.write:
            source.write_bytes(updated)
            target.write_bytes(updated)
            print('Updated only the full-text byte count; copied curated docs/claude.txt to the site.')
        else:
            rendered = target.read_bytes()
            validate_guide(rendered, headings)
            if curated != updated:
                raise ValueError('Full-text size is stale. Run python scripts/sync_legacy_claude.py --site=' + args.site + ' --write and commit the pointer update.')
            if rendered != curated:
                raise ValueError('Site claude.txt differs from curated docs/claude.txt. Rebuild the site.')
        print(f'Curated guide: {len(updated)} bytes, {len(headings)} retained headings; full site text: {len(full_text)} bytes.')
    except (OSError, ValueError, KeyError) as error:
        parser.exit(1, str(error) + '\n')
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
