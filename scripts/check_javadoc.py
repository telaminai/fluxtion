"""Check API index names, exact Javadoc anchors, and pinned tagged Java source."""
from html import unescape
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import unquote, urlsplit
import argparse
import hashlib
import json
import re
import subprocess
import markdown

ROOT = Path(__file__).resolve().parents[1]


class Tables(HTMLParser):
    def __init__(self):
        super().__init__()
        self.rows = []
        self.cells = None
        self.links = []
        self.anchor = None

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == 'tr':
            self.cells, self.links = [], []
        elif tag in ('td', 'th') and self.cells is not None:
            self.cells.append('')
        elif tag == 'a' and self.cells:
            self.anchor = dict(href=attrs.get('href', ''), label='', cell=len(self.cells) - 1)

    def handle_data(self, value):
        if self.cells:
            self.cells[-1] += value
        if self.anchor is not None:
            self.anchor['label'] += value

    def handle_endtag(self, tag):
        if tag == 'a' and self.anchor is not None:
            self.anchor['label'] = self.anchor['label'].strip()
            self.links.append(self.anchor)
            self.anchor = None
        elif tag == 'tr' and self.cells is not None:
            self.rows.append(([cell.strip() for cell in self.cells], self.links))
            self.cells = None


def check_target(html, path, fragment, label, artifact, version):
    name = Path(path).stem
    if f'{artifact} {version} API' not in html:
        raise ValueError(f'Wrong version: {label}')
    declaration = re.search(r'<meta name="description" content="declaration: ([^"]+)"', html)
    package = str(Path(path).parent).replace('/', '.')
    if not declaration or f'package: {package},' not in declaration[1]:
        raise ValueError(f'Not the named Java declaration: {label}')
    if not re.search(r'(?:class|interface|enum(?: class)?|annotation type): ' + re.escape(name) + r'(?:,|$)', declaration[1]):
        raise ValueError(f'Wrong class: {label}')
    if fragment:
        ids = {unescape(value) for value in re.findall(r'\bid="([^"]+)"', html)}
        if fragment not in ids or fragment.split('(')[0] != label.split('.')[-1]:
            raise ValueError(f'Wrong or missing method anchor: {label} -> {fragment}')
        if '.' in label and label.split('.')[0] != name:
            raise ValueError(f'Wrong method owner: {label}')
    elif label.lstrip('@') != name:
        raise ValueError(f'Wrong class destination: {label} -> {name}')


def source_text(path, digest, lock, offline):
    local = ROOT / path
    if local.is_file() and hashlib.sha256(local.read_bytes()).hexdigest() == digest:
        return local.read_text()
    cached = ROOT / 'build-reports/javadoc/source' / path
    if not cached.exists():
        if offline:
            raise ValueError(f'Missing pinned source: {path}')
        cached.parent.mkdir(parents=True, exist_ok=True)
        url = 'https://raw.githubusercontent.com/telaminai/fluxtion/' + lock['source']['ref'] + '/' + path
        subprocess.run(['curl', '--fail', '--silent', '--show-error', '--location',
                        '--proto', '=https', '--proto-redir', '=https', '--max-time', '60',
                        '--output', str(cached), url], check=True)
    if hashlib.sha256(cached.read_bytes()).hexdigest() != digest:
        raise ValueError(f'Tagged source digest differs: {path}')
    return cached.read_text()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--site', default='site')
    parser.add_argument('--offline', action='store_true')
    args = parser.parse_args()
    site = (ROOT / args.site).resolve()
    lock = json.loads((ROOT / 'javadoc-lock.json').read_text())
    checked, source_paths, annotations = [], set(), set()
    for page in ('annotations', 'dataflow'):
        html = markdown.markdown((ROOT / f'docs-site/reference/{page}.md').read_text(), extensions=['tables'])
        tables = Tables()
        tables.feed(html)
        for cells, links in tables.rows:
            api_links = [link for link in links if '/api/' in link['href']]
            sources = [link for link in links if '/blob/' in link['href']]
            if cells[0].startswith('@'):
                if len(api_links) != 1 or len(sources) != 1:
                    raise ValueError(f'Missing annotation API/source link: {cells[0]}')
            if page == 'dataflow' and len(cells) == 3 and api_links:
                # Every named entry point, separated by commas, must be a link.
                expected = cells[1].split(', ')
                if expected != [link['label'] for link in api_links]:
                    raise ValueError(f'Unlinked DataFlow entry point: {cells[0]}')
            paired = set()
            for link in api_links:
                url = urlsplit(link['href'])
                target = (site / 'reference' / page / unquote(url.path)).resolve()
                entry = next((item for item in lock['artifacts'] if target.is_relative_to(site / item['destination'])), None)
                if not entry:
                    raise ValueError(f'Unpinned Javadoc destination: {link["href"]}')
                path = target.relative_to(site / entry['destination']).as_posix()
                label = cells[0] if link['label'] == 'Javadoc' else link['label']
                check_target(target.read_text(), path, unquote(url.fragment), label, entry['artifact'], entry['version'])
                java = entry['artifact'] + '/src/main/java/' + path.removesuffix('.html') + '.java'
                paired.add(java)
                if page == 'annotations' and cells[0].startswith('@'):
                    annotations.add(path)
                checked.append(dict(page=page, label=label, destination=target.relative_to(site).as_posix(), anchor=unquote(url.fragment)))
            for link in sources:
                prefix = lock['source']['repository'] + '/blob/' + lock['source']['ref'] + '/'
                if not link['href'].startswith(prefix):
                    raise ValueError(f'Wrong source repository or version: {link["href"]}')
                path = link['href'].removeprefix(prefix)
                if path not in paired or path not in lock['source']['files']:
                    raise ValueError(f'Source does not match the named Javadoc class: {path}')
                text = source_text(path, lock['source']['files'][path], lock, args.offline)
                package = path.split('/src/main/java/', 1)[1].rsplit('/', 1)[0].replace('/', '.')
                if f'package {package};' not in text or not re.search(r'\b(?:class|interface|enum)\s+' + re.escape(Path(path).stem) + r'\b', text):
                    raise ValueError(f'Wrong Java declaration: {path}')
                source_paths.add(path)
    published = set()
    runtime = site / 'api/1.3.0/runtime'
    for path in (runtime / 'com/telamin/fluxtion/runtime/annotations').rglob('*.html'):
        if 'annotation type:' in path.read_text() and '/class-use/' not in path.as_posix():
            published.add(path.relative_to(runtime).as_posix())
    if annotations != published or source_paths != set(lock['source']['files']):
        raise ValueError(f'Incomplete API/source index: missing annotations {published - annotations}; missing source {set(lock["source"]["files"]) - source_paths}')
    report = dict(annotations=len(annotations), javadoc_links=len(checked), source_links=len(source_paths), source_ref=lock['source']['ref'], source_commit=lock['source']['commit'], checks=checked)
    (ROOT / 'build-reports/JAVADOC-CHECKS.json').write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps({key: value for key, value in report.items() if key != 'checks'}, indent=2))


if __name__ == '__main__':
    main()
