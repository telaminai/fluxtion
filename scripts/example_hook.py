"""MkDocs includes the checked examples at build time, without editing page sources."""
import importlib.util, json, re, hashlib, textwrap, posixpath
from pathlib import Path
from zipfile import ZipFile
from xml.dom.minidom import parseString

spec=importlib.util.spec_from_file_location('fluxtion_example_content',Path(__file__).with_name('example_content.py'))
content=importlib.util.module_from_spec(spec)
spec.loader.exec_module(content)

def on_page_markdown(markdown, **kwargs):
    if '<!-- risk-' in markdown:
        root=Path(__file__).resolve().parents[1]
        lock=json.loads((root/'risk-example-lock.json').read_text())
        archive=root/lock['archive']
        if hashlib.sha256(archive.read_bytes()).hexdigest()!=lock['archive_sha256']:
            raise ValueError('Recorded risk example archive changed')
        with ZipFile(archive) as package:
            for name,digest in lock['files'].items():
                if hashlib.sha256(package.read('risk-project/'+name)).hexdigest()!=digest:
                    raise ValueError('Recorded risk example source changed: '+name)
            def risk_file(match):
                name=match[1]
                if name not in lock['files']:raise ValueError('Unpinned risk source: '+name)
                code=package.read('risk-project/'+name).decode()
                language='xml' if name.endswith('.xml') else 'java'
                if language=='xml':
                    code='\n'.join(line for line in parseString(code).toprettyxml(indent='  ').splitlines() if line.strip())
                else:
                    # These tiny recorded files have no delimiters inside string literals.
                    # Format whitespace only; the downloadable source remains byte-identical.
                    literals=re.findall(r'"(?:\\.|[^"\\])*"',code)
                    if any(any(c in literal for c in ';{}') for literal in literals):
                        raise ValueError('Review risk formatting for a new string literal')
                    code=re.sub(r';\s*',';\n',code)
                    code=re.sub(r'\{\s*','{\n',code)
                    code=re.sub(r'\s*\}', '\n}\n',code)
                    lines=[];depth=0
                    for line in code.splitlines():
                        line=line.strip()
                        if not line:continue
                        if line.startswith('}'):depth-=1
                        lines.append('    '*max(depth,0)+line)
                        if line.endswith('{'):depth+=1
                    code='\n'.join(lines)
                return '```'+language+'\n'+code.rstrip()+'\n```'
            markdown=re.sub(r'<!-- risk-file:([^ ]+) -->',risk_file,markdown)
        markdown=markdown.replace('<!-- risk-output -->','```text\n'+'\n'.join(lock['traces'])+'\n```')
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
    rendered=content.render(markdown)
    if 'DataFlowBuilder' in rendered and ('.build(' in rendered or 'FluxtionInterpreter.interpret(' in rendered):
        parent=posixpath.dirname(kwargs['page'].file.src_uri)
        compile_link=posixpath.relpath('build/compile.md',parent or '.')
        embed_link=posixpath.relpath('run/embedding.md',parent or '.')
        note=('<!-- hosted-build-boundary -->\n'
              '`DataFlowBuilder...build()` and `FluxtionInterpreter.interpret(...)` call the hosted compiler. '
              'For deployment, put the same graph declarations in `FluxtionGraphBuilder.buildGraph`, '
              f'[generate during the Maven build]({compile_link}), and [run the generated class]({embed_link}).\n\n')
        if '</p>' in rendered:
            index=rendered.index('</p>')+4
            rendered=rendered[:index]+'\n\n'+note+rendered[index:].lstrip('\n')
        else:
            first,rest=rendered.split('\n',1)
            rendered=first+'\n\n'+note+rest.lstrip('\n')
    return rendered
