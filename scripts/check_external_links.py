"""Check rendered public links and pinned Maven artifacts without authentication."""
from concurrent.futures import ThreadPoolExecutor, as_completed
from datetime import datetime, timezone
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import unquote, urldefrag, urlsplit
import argparse
import hashlib
import ipaddress
import json
import re
import subprocess
import tempfile
import threading

ROOT = Path(__file__).resolve().parents[1]


class Links(HTMLParser):
    def __init__(self):
        super().__init__()
        self.links = set()
        self.ids = set()

    def handle_starttag(self, tag, attrs):
        values = dict(attrs)
        for key in ('id', 'name'):
            if values.get(key):
                self.ids.add(values[key])
        if tag == 'a' and values.get('href'):
            self.links.add(values['href'])


def public_url(url):
    parsed = urlsplit(url)
    host = parsed.hostname or ''
    if parsed.scheme not in ('http', 'https') or parsed.username or parsed.password:
        return False
    if host in ('localhost', 'localhost.localdomain') or host.endswith(('.local', '.internal')):
        return False
    try:
        return ipaddress.ip_address(host).is_global
    except ValueError:
        return bool(host and '.' in host)


def owned_address(url):
    parsed = urlsplit(url)
    host = (parsed.hostname or '').lower()
    if host in ('telaminai.github.io', 'fluxtion-playground.dev', 'telamin.com', 'www.telamin.com'):
        return True
    if host in ('github.com', 'raw.githubusercontent.com', 'codeload.github.com'):
        return parsed.path.split('/')[1:2] == ['telaminai']
    if host == 'repo.repsy.io':
        return parsed.path.startswith('/mvn/fluxtion/')
    return False


def problem_level(result, third_party='warn'):
    if result['status'] == 'passed':
        return None
    if (result['status'] == 'refused-non-public-url' or result['kind'] == 'artifact'
            or owned_address(result['url']) or third_party == 'fail'):
        return 'error'
    return 'warning'


def redirected_elsewhere(original, final):
    """Allow a transport upgrade or trailing slash, not a different page/version."""
    a, b = urlsplit(original), urlsplit(final)
    return (a.hostname, a.port, unquote(a.path).rstrip('/'), a.query) != (b.hostname, b.port, unquote(b.path).rstrip('/'), b.query)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--site', default='site')
    parser.add_argument('--workers', type=int, default=6)
    parser.add_argument('--third-party', choices=('warn', 'fail'), default='warn',
                        help='Warnings do not block a release; owned links and artifacts always must pass.')
    args = parser.parse_args()
    site = ROOT / args.site
    reports = ROOT / 'build-reports'
    reports.mkdir(exist_ok=True)
    targets = {}
    for page in sorted(site.rglob('*.html')):
        if page.is_relative_to(site / 'api'):
            continue  # Published Javadoc is checked separately.
        parsed = Links()
        parsed.feed(page.read_text())
        for link in parsed.links:
            if urlsplit(link).scheme not in ('http', 'https'):
                continue
            base, fragment = urldefrag(link)
            record = targets.setdefault(base, {'pages': set(), 'fragments': set(), 'kind': 'link'})
            record['pages'].add(page.relative_to(site).as_posix())
            if fragment:
                record['fragments'].add(fragment)

    pins = json.loads((reports / 'VERSION-CHECKS.json').read_text())['pins']
    for artifact, version in pins.items():
        repository = ('https://repo.maven.apache.org/maven2' if artifact == 'fluxtion-maven-plugin'
                      else 'https://repo.repsy.io/mvn/fluxtion/fluxtion-public')
        url = f'{repository}/com/telamin/fluxtion/{artifact}/{version}/{artifact}-{version}.pom'
        targets[url] = {'pages': {'reference/versions/index.html'}, 'fragments': set(), 'kind': 'artifact'}

    host_limits = {}
    for url in targets:
        host = urlsplit(url).hostname
        host_limits.setdefault(host, threading.Semaphore(2))

    def check(url):
        target = targets[url]
        result = {'url': url, 'kind': target['kind'], 'pages': sorted(target['pages'])}
        if not public_url(url):
            result.update(status='refused-non-public-url', http_status=0)
            return result
        with host_limits[urlsplit(url).hostname], tempfile.TemporaryDirectory(dir=reports) as temp:
            body = Path(temp) / 'response'
            command = ['curl', '--silent', '--show-error', '--location', '--max-redirs', '5',
                       '--proto', '=http,https', '--proto-redir', '=http,https',
                       '--connect-timeout', '10', '--max-time', '30', '--retry', '1',
                       '--retry-delay', '1', '--retry-max-time', '35',
                       '--user-agent', 'Fluxtion-Documentation-LinkCheck/1.0',
                       '--output', str(body), '--write-out', '%{json}', url]
            process = subprocess.run(command, text=True, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
            try:
                meta = json.loads(process.stdout)
            except json.JSONDecodeError:
                meta = {}
            code = int(meta.get('http_code', 0))
            result.update(http_status=code, final_url=meta.get('url_effective', url),
                          content_type=meta.get('content_type', ''), redirects=meta.get('num_redirects', 0))
            if process.returncode or not 200 <= code < 300:
                result.update(status='failed', error=process.stderr.strip() or f'HTTP {code}')
                return result
            result['status'] = 'passed'
            if redirected_elsewhere(url, result['final_url']):
                result.update(status='failed', error='Redirect changes the destination; review and update the link')
            data = body.read_bytes()
            if target['kind'] == 'artifact':
                result['sha256'] = hashlib.sha256(data).hexdigest()
            fragments = []
            if target['fragments']:
                html = Links()
                if 'html' in result['content_type']:
                    html.feed(data.decode('utf-8', errors='replace'))
                for fragment in sorted(target['fragments']):
                    decoded = unquote(fragment)
                    if decoded in html.ids or 'user-content-' + decoded in html.ids:
                        state = 'passed'
                    elif re.fullmatch(r'L\d+(?:-L\d+)?', decoded) and urlsplit(url).hostname == 'github.com':
                        state = 'dynamic-source-line-not-checked'
                    elif 'html' not in result['content_type']:
                        state = 'non-html-fragment-not-checked'
                    else:
                        state = 'missing-fragment'
                        result['status'] = 'failed'
                    fragments.append({'fragment': fragment, 'status': state})
            result['fragments'] = fragments
            return result

    results = []
    with ThreadPoolExecutor(max_workers=args.workers) as executor:
        futures = [executor.submit(check, url) for url in sorted(targets)]
        for future in as_completed(futures):
            result = future.result()
            result['severity'] = problem_level(result, args.third_party)
            result['required'] = result['kind'] == 'artifact' or owned_address(result['url'])
            results.append(result)
            if result['severity']:
                message = json.dumps({key: result[key] for key in ('url', 'status', 'http_status')})
                escaped = message.replace('%', '%25').replace('\r', '%0D').replace('\n', '%0A')
                print(f"::{result['severity']}::{escaped}", flush=True)
            if len(results) % 25 == 0:
                print(f'Checked {len(results)}/{len(targets)} public URLs', flush=True)
    results.sort(key=lambda item: item['url'])
    failures = [r for r in results if r['severity'] == 'error']
    warnings = [r for r in results if r['severity'] == 'warning']
    unchecked = [{'url': r['url'], **fragment} for r in results for fragment in r.get('fragments', [])
                 if fragment['status'].endswith('not-checked')]
    report = {'checked_at': datetime.now(timezone.utc).isoformat(), 'requests_authenticated': False,
              'urls_checked': len(results), 'passed': len(results) - len(failures) - len(warnings),
              'failed': len(failures), 'warnings': len(warnings), 'third_party_policy': args.third_party,
              'required_targets': sum(r['required'] for r in results),
              'unverified_fragments': unchecked, 'results': results}
    (reports / 'EXTERNAL-LINK-CHECKS.json').write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps({key: value for key, value in report.items() if key not in ('results', 'unverified_fragments')}, indent=2))
    return bool(failures)


if __name__ == '__main__':
    raise SystemExit(main())
