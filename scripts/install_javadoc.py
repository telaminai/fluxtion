"""Install only the pinned, published Javadoc archives after MkDocs has built."""
from pathlib import Path, PurePosixPath
from zipfile import ZipFile
import argparse
import hashlib
import json
import shutil
import stat
import subprocess

ROOT = Path(__file__).resolve().parents[1]


def verified_archive(path, expected):
    actual = hashlib.sha256(path.read_bytes()).hexdigest()
    if actual != expected:
        raise ValueError(f'SHA-256 mismatch: {path.name}: {actual}')
    return actual


def safe_members(archive):
    names = set()
    for info in archive.infolist():
        path = PurePosixPath(info.filename)
        if (path.is_absolute() or '..' in path.parts or '\\' in info.filename
                or stat.S_ISLNK(info.external_attr >> 16) or info.filename in names):
            raise ValueError(f'Unsafe or duplicate Javadoc member: {info.filename}')
        names.add(info.filename)
    return names


def install(entry, cache, site, offline=False):
    archive = cache / entry['url'].rsplit('/', 1)[1]
    if not archive.exists():
        if offline:
            raise ValueError(f'Missing cached Javadoc: {archive.name}')
        temporary = archive.with_suffix('.download')
        subprocess.run(['curl', '--fail', '--silent', '--show-error', '--location',
                        '--proto', '=https', '--proto-redir', '=https', '--max-time', '120',
                        '--output', str(temporary), entry['url']], check=True)
        verified_archive(temporary, entry['sha256'])
        temporary.replace(archive)
    digest = verified_archive(archive, entry['sha256'])
    destination = (site / entry['destination']).resolve()
    if not destination.is_relative_to(site / 'api') or destination == site / 'api':
        raise ValueError('Javadoc destination must be below site/api/')
    with ZipFile(archive) as package:
        names = safe_members(package)
        for name in entry['samples']:
            html = package.read(name).decode()
            if f"{entry['artifact']} {entry['version']} API" not in html:
                raise ValueError(f'Wrong Javadoc identity: {name}')
        if destination.exists():
            shutil.rmtree(destination)
        destination.mkdir(parents=True)
        package.extractall(destination)
    return dict(artifact=entry['artifact'], version=entry['version'], sha256=digest,
                destination=entry['destination'], files=sum(not n.endswith('/') for n in names))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--site', default='site')
    parser.add_argument('--offline', action='store_true')
    args = parser.parse_args()
    site = (ROOT / args.site).resolve()
    if not site.is_relative_to(ROOT) or not (site / 'index.html').exists():
        raise ValueError('Build the documentation site first, inside this checkout')
    cache = ROOT / 'build-reports/javadoc'
    cache.mkdir(parents=True, exist_ok=True)
    lock = json.loads((ROOT / 'javadoc-lock.json').read_text())
    results = [install(entry, cache, site, args.offline) for entry in lock['artifacts']]
    (ROOT / 'build-reports/JAVADOC-INSTALL.json').write_text(json.dumps(results, indent=2) + '\n')
    print(json.dumps(results, indent=2))


if __name__ == '__main__':
    main()
