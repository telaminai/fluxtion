"""Package checked guide sources, or check that published downloads match them exactly."""
import argparse
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parents[1]
PROJECTS = {'timers': 'timers-1.3.0.zip', 'mongoose-timers': 'mongoose-timers-1.4.0.zip', 'runtime-bindings': 'runtime-bindings-1.3.0.zip'}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true')
    args = parser.parse_args()
    for project, name in PROJECTS.items():
        source = ROOT / 'public-inputs' / project
        files = [source / name for name in ('pom.xml', 'README.md', 'LICENSE', '.gitignore', 'expected-output.txt')]
        files += sorted(path for path in (source / 'src').rglob('*') if path.is_file())
        if any(path.is_symlink() or not path.is_file() for path in files):
            raise ValueError('Missing source or symlink in ' + project)
        expected = {project + '/' + path.relative_to(source).as_posix(): path.read_bytes() for path in files}
        archive = ROOT / 'docs-site/assets/examples' / name
        if args.check:
            with ZipFile(archive) as package:
                if len(package.namelist()) != len(expected) or set(package.namelist()) != set(expected):
                    raise ValueError('Download file list differs: ' + name)
                for member, data in expected.items():
                    if package.read(member) != data:
                        raise ValueError('Download source differs: ' + member)
        else:
            with ZipFile(archive, 'w', compression=ZIP_DEFLATED) as package:
                for member, data in sorted(expected.items()):
                    info = ZipInfo(member, date_time=(2027, 1, 1, 0, 0, 0))
                    info.compress_type = ZIP_DEFLATED
                    info.external_attr = 0o100644 << 16
                    package.writestr(info, data)
        print(('Checked ' if args.check else 'Packaged ') + name + ': ' + str(len(expected)) + ' source files')


if __name__ == '__main__':
    main()
