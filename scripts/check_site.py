from pathlib import Path
from html.parser import HTMLParser
from urllib.parse import urlsplit, unquote
import json, re, hashlib, runpy, sys
import yaml

root=Path(__file__).resolve().parents[1]
public_candidate='--preview' not in sys.argv
site=(root/next((a.split('=',1)[1] for a in sys.argv if a.startswith('--site=')),'site' if public_candidate else 'site-preview')).resolve()
class Page(HTMLParser):
    def __init__(self):
        super().__init__(); self.ids=set(); self.refs=[]; self.assets=[]; self.article=False; self.article_text=[]
    def handle_starttag(self,tag,attrs):
        if tag=='article':self.article=True
        a=dict(attrs)
        if 'id' in a:self.ids.add(a['id'])
        for key in ('href','src','srcset'):
            if key in a:
                self.refs.append(a[key])
                if key in ('src','srcset') or (tag=='link' and a.get('rel') in ('stylesheet','icon','preload')):self.assets.append(a[key])

    def handle_endtag(self,tag):
        if tag=='article':self.article=False
    def handle_data(self,data):
        if self.article and data.strip():self.article_text.append(data.strip())


def front_matter_errors(md, page):
    """MkDocs can silently render malformed metadata as ordinary page text."""
    errors=[]
    lines=md.removeprefix('\ufeff').splitlines()
    metadata={}
    if lines and lines[0].strip()=='---':
        closing=next((i for i,line in enumerate(lines[1:],1) if line.strip() in ('---','...')),None)
        if closing is None:
            errors.append('front matter has no closing delimiter')
        else:
            try:
                metadata=yaml.safe_load('\n'.join(lines[1:closing]))
                if not isinstance(metadata,dict):
                    errors.append('front matter must be a YAML mapping')
                    metadata={}
            except yaml.YAMLError as error:
                errors.append('invalid YAML front matter: '+str(error).splitlines()[0])
    # Material can insert the navigation title before leaked metadata.
    beginnings=[chunk.lstrip()[:500] for chunk in page.article_text[:3]]
    keys={'hide','title','description','template',*map(str,metadata)}
    if any(beginning.startswith('---') or any(re.match(re.escape(key)+r'\s*:',beginning) for key in keys) for beginning in beginnings):
        errors.append('rendered article begins with front matter text')
    return errors

parsed={}
for p in site.rglob('*.html'):
    if p.is_relative_to(site/'api'):continue
    obj=Page();obj.feed(p.read_text());parsed[p.resolve()]=obj
broken=[];external=[];count=0
for p,obj in parsed.items():
    for asset in obj.assets:
        if asset.startswith(('https:','http:','//')):external.append([str(p.relative_to(site)),asset])
    for ref in obj.refs:
        u=urlsplit(ref)
        if u.scheme or u.netloc:continue
        local_path=unquote(u.path)
        if public_candidate and local_path.startswith('/fluxtion/'):
            local_path='/'+local_path.removeprefix('/fluxtion/')
        target=((site/local_path.lstrip('/')) if local_path.startswith('/') else p.parent/local_path).resolve() if local_path else p
        if target.is_relative_to(site/'api'):continue  # Checked by check_javadoc.py.
        count+=1
        if target.is_dir():target=target/'index.html'
        if not target.is_relative_to(site):raise RuntimeError('Link escaped rendered site: '+ref)
        if not target.exists():broken.append([str(p.relative_to(site)),ref,'missing file'])
        elif u.fragment and target in parsed and unquote(u.fragment) not in parsed[target].ids:
            broken.append([str(p.relative_to(site)),ref,'missing anchor'])

nav=json.loads((root/'mkdocs.yml').read_text().split('nav: ',1)[1])
def leaves(value):
    if isinstance(value,str):yield value
    elif isinstance(value,list):
        for v in value:yield from leaves(v)
    elif isinstance(value,dict):
        for v in value.values():yield from leaves(v)
paths=list(leaves(nav))
assert paths and len(paths)==len(set(paths))
off_menu={'maintainers/docs.md'}
authored={p.relative_to(root/'docs-site').as_posix() for p in (root/'docs-site').rglob('*.md')}
assert set(paths)==authored-off_menu
assert off_menu <= authored
written=[];placeholders=[];front_matter=[]
for path in paths+sorted(off_menu):
    md=(root/'docs-site'/path).read_text()
    (placeholders if 'not written yet' in md.lower() else written).append(path)
    target=site/(path[:-3]+('/index.html' if not path.endswith('index.md') else '.html'))
    if path.endswith('index.md'):target=site/path.replace('.md','.html')
    assert target.exists(),target
    for error in front_matter_errors(md,parsed[target.resolve()]):front_matter.append([path,error])
    if public_candidate:
        assert 'Draft, not published' not in target.read_text(),target
        assert 'http://127.0.0.1:8123' not in target.read_text(),target
    else:assert 'Draft, not published' in target.read_text(),target


report=dict(front_matter_errors=front_matter,menu_pages=len(paths),off_menu_pages=sorted(off_menu),written_pages=written,placeholder_pages=len(placeholders),local_references=count,broken=broken,external_render_assets=external)
(root/'build-reports').mkdir(exist_ok=True)
(root/'build-reports'/('PUBLIC-CANDIDATE-CHECKS.json' if public_candidate else 'SITE-LATEST-CHECKS.json')).write_text(json.dumps(report,indent=2)+'\n')
print(json.dumps({k:v if k!='written_pages' else len(v) for k,v in report.items()},indent=2))
assert not broken,broken
assert not external,external

assert not front_matter,front_matter
