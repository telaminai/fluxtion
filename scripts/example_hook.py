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
            item=manifest[match[2]];data=(root/item['file']).read_bytes()
            if hashlib.sha256(data).hexdigest()!=item['source_sha256']:raise ValueError('Public source changed')
            if 'lines' in item:
                start,end=item['lines']
                code=textwrap.dedent('\n'.join(data.decode().splitlines()[start-1:end]))
            else:
                code=re.findall('```'+item['language']+'\\n(.*?)\\n```',data.decode(),re.S)[item['index']]
            if hashlib.sha256(code.encode()).hexdigest()!=item['code_sha256']:raise ValueError('Public excerpt changed')
            return textwrap.indent('```'+item['language']+'\n'+code+'\n```',match[1])
        markdown=re.sub(r'^([ \t]*)<!-- public-code:([a-z-]+) -->[ \t]*$',public_include,markdown,flags=re.M)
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
    # Explain a hosted construction at the first code block that actually calls it.
    # A name in prose, a source link or a catalogue entry is not a call site.
    noted=False
    def hosted_note(match):
        nonlocal noted
        indent,code=match.group(1,2)
        builds_flow='DataFlowBuilder' in code and re.search(r'\.build\s*\(',code)
        interprets=re.search(r'FluxtionInterpreter\.interpret\s*\(',code)
        if noted or not (builds_flow or interprets):return match[0]
        noted=True
        parent=posixpath.dirname(kwargs['page'].file.src_uri)
        signin=posixpath.relpath('build/sign-in.md',parent or '.')
        note=f'This graph-construction call uses the hosted compiler; [sign in before running it]({signin}).'
        return match[0]+'\n\n'+indent+note+'\n'
    return re.sub(r'(?ms)^([ \t]*)```java[^\n]*\n(.*?)^\1```[ \t]*$',hosted_note,rendered)
