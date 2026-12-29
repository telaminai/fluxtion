"""MkDocs includes the checked examples at build time, without editing page sources."""
import importlib.util, json, re, hashlib, textwrap
from pathlib import Path

spec=importlib.util.spec_from_file_location('fluxtion_example_content',Path(__file__).with_name('example_content.py'))
content=importlib.util.module_from_spec(spec)
spec.loader.exec_module(content)

def on_page_markdown(markdown, **kwargs):
    if '<!-- public-code:' in markdown:
        root=Path(__file__).resolve().parents[1]/'public-inputs'
        manifest=json.loads((root/'manifest.json').read_text())
        def public_include(match):
            item=manifest[match[1]];data=(root/item['file']).read_bytes()
            if hashlib.sha256(data).hexdigest()!=item['source_sha256']:raise ValueError('Public source changed')
            if 'lines' in item:
                start,end=item['lines']
                code=textwrap.dedent('\n'.join(data.decode().splitlines()[start-1:end]))
            else:
                code=re.findall('```'+item['language']+'\\n(.*?)\\n```',data.decode(),re.S)[item['index']]
            if hashlib.sha256(code.encode()).hexdigest()!=item['code_sha256']:raise ValueError('Public excerpt changed')
            return '```'+item['language']+'\n'+code+'\n```'
        markdown=re.sub(r'<!-- public-code:([a-z-]+) -->',public_include,markdown)
    if '<!-- gym-config:' in markdown:
        root=Path(__file__).resolve().parents[1]/'gym-inputs'
        data=(root/'server-config.yml').read_bytes()
        if hashlib.sha256(data).hexdigest()!=json.loads((root/'manifest.json').read_text())['sha256']:raise ValueError('Gym configuration changed after review')
        sections={};key=None
        for line in data.decode().splitlines():
            if not line.strip() or line.lstrip().startswith('#'):continue
            if line and not line[0].isspace():key=line.split(':',1)[0];sections[key]=[]
            if key:sections[key].append(line)
        def include(match):
            selected='\n\n'.join('\n'.join(sections[key]) for key in match[1].split(','))
            return '```yaml\n'+selected+'\n```'
        markdown=re.sub(r'<!-- gym-config:([a-zA-Z,]+) -->',include,markdown)
    return content.render(markdown)
