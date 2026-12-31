"""Generate local relative legacy routes after authored pages and search are built."""
from pathlib import Path
from html import escape, unescape
from html.parser import HTMLParser
import json,posixpath,re,shutil
ROOT=Path(__file__).resolve().parents[1]
PUBLIC='https://telaminai.github.io/fluxtion/'
class Ids(HTMLParser):
    def __init__(self):super().__init__();self.ids=set()
    def handle_starttag(self,tag,attrs):
        a=dict(attrs)
        if a.get('id'):self.ids.add(a['id'])
def route(name):
    value=name.removesuffix('.md').removeprefix('docs/')
    return value.removesuffix('/index')+'/' if value!='index' else ''
def target_file(site,url):return site/url.split('#')[0]/'index.html'
def on_post_build(config,**kwargs):
    site=Path(config['site_dir']);records=json.loads((ROOT/'legacy-routes.json').read_text());report=[]
    for row in records:
        old=route(row['path']);new=route(row['destination']);dest=target_file(site,new)
        if not dest.is_file():raise ValueError('Missing legacy destination: '+new)
        if old==new:
            report.append(dict(source=old,target=new,action='retained'));continue
        out=site/old/'index.html'
        if out.exists():raise ValueError('Redirect would replace an authored page: '+old)
        ids=Ids();ids.feed(dest.read_text());anchors={a:new+'#'+a for a in sorted(ids.ids)}
        if row['path']=='docs/home/quickstart-aot.md':
            for name in ['1-getting-an-api-key','1-sign-in-to-the-compiler','getting-an-api-key','sign-in-to-the-compiler']:
                anchors[name]='build/sign-in/'
        base=posixpath.relpath(new or '.',old or '.')+'/'
        mapped={key:posixpath.relpath(value.split('#')[0] or '.',old or '.')+'/'+('#'+value.split('#',1)[1] if '#' in value else '') for key,value in anchors.items()}
        payload=json.dumps(mapped,ensure_ascii=True).replace('<','\\u003c')
        # Meta refresh is inside noscript: it cannot race the hash-aware JS redirect.
        html='<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="robots" content="noindex"><title>Page moved — Fluxtion</title>'
        full=escape(PUBLIC+new,quote=True)
        html+='<link rel="canonical" href="'+escape(base,quote=True)+'"><noscript><meta http-equiv="refresh" content="0;url='+escape(base,quote=True)+'"></noscript></head><body><p>This page has moved to <a href="'+full+'">'+full+'</a>.</p>'
        html+='<script>(()=>{const links='+payload+';let hash="";try{hash=decodeURIComponent(location.hash.slice(1))}catch(e){}const url=new URL(links[hash]||'+json.dumps(base)+',location.href);url.search=location.search;location.replace(url.href)})();</script></body></html>'
        out.parent.mkdir(parents=True,exist_ok=True);out.write_text(html)
        report.append(dict(source=old,target=new,action='redirect',anchors=anchors))
    # Preserve the versioned schema and the still-valid window illustration exactly.
    assets=[('legacy-assets/troubleshooting/errors/fluxtion-diagnostics-1.0.schema.json','troubleshooting/errors/fluxtion-diagnostics-1.0.schema.json')]
    for src,dest in assets:
        source=site/src
        if not source.exists():raise ValueError('Missing legacy asset: '+src)
        target=site/dest;target.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(source,target)
    windows=ROOT/'docs/images/tumbling_vs_sliding_windows.png'
    if windows.exists():
        target=site/'images/tumbling_vs_sliding_windows.png';target.parent.mkdir(exist_ok=True);shutil.copyfile(windows,target)
    owners=['rules/','rules/extensions/','reference/limits/','reference/versions/','build/sign-in/','start/with-claude/','start/by-hand/','from-words-to-system/']
    public=PUBLIC
    search=json.loads((site/'search/search_index.json').read_text())
    class Plain(HTMLParser):
        def __init__(self):super().__init__();self.parts=[]
        def handle_data(self,value):self.parts.append(value)
    text=['Fluxtion documentation — generated from canonical rendered pages', 'Read rules, limits and the current version table first. Historical pages retain their dates and versions.', '', *[public+value for value in owners], '']
    for entry in search['docs']:
        plain=Plain();plain.feed(entry['text'])
        text+=['## '+entry['title'],public+entry['location'],unescape(' '.join(plain.parts)).rstrip(),'']
    (site/'claude-full.txt').write_text('\n'.join(text)+'\n')
    shutil.copyfile(ROOT/'docs/claude.txt',site/'claude.txt')
    report_dir=site.parent/'build-reports';report_dir.mkdir(exist_ok=True)
    (report_dir/'LEGACY-ROUTE-CHECKS.json').write_text(json.dumps(report,indent=2)+'\n')
