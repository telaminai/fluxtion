"""Offline example inclusion. The private preview is explicit; release is the default CLI gate."""
from pathlib import Path
import argparse, hashlib, json, re, subprocess, textwrap, functools, importlib.util, os

ROOT = Path(__file__).resolve().parents[1]

def require(condition, message):
    if not condition:
        raise ValueError(message)

def read_json(path):
    return json.loads(path.read_text())

def checked_file(root, name, hashes):
    path=(root/name).resolve()
    require(path.is_relative_to(root.resolve()), 'Source path leaves the checked snapshot')
    require(path.is_file(), 'Missing example file: '+name)
    require(name in hashes, 'File has no test-bound digest: '+name)
    require(hashlib.sha256(path.read_bytes()).hexdigest()==hashes[name], 'Source changed after its recorded check: '+name)
    return path.read_text()

def region(source, name):
    starts=list(re.finditer(r'^[ \t]*// docs:start '+re.escape(name)+r'[ \t]*$',source,re.M))
    ends=list(re.finditer(r'^[ \t]*// docs:end '+re.escape(name)+r'[ \t]*$',source,re.M))
    require(len(starts)==len(ends)==1, 'Missing or duplicate snippet marks: '+name)
    require(starts[0].end()<ends[0].start(), 'Reversed snippet marks: '+name)
    result=source[starts[0].end():ends[0].start()].strip('\n')
    require('docs:start' not in result and 'docs:end' not in result, 'Nested snippet marks: '+name)
    require(bool(result.strip()), 'Empty snippet: '+name)
    return result

def expected_lines(test, method, example):
    # This adapter deliberately accepts one simple literal List.of assertion only.
    methods=re.findall(r'@Test\s+void '+re.escape(method)+r'\(\)\s*\{(.*?)\n    \}',test,re.S)
    require(len(methods)==1, 'Missing or ambiguous output test method: '+method)
    assertion=re.fullmatch(r'\s*assertEquals\(List\.of\((.*?)\),\s*run\("'+re.escape(example)+r'"\)\);\s*',methods[0],re.S)
    require(assertion is not None, 'Output is not a complete literal assertion for '+example)
    literals=re.findall(r'"(?:\\.|[^"\\])*"',assertion[1])
    remainder=re.sub(r'"(?:\\.|[^"\\])*"','',assertion[1])
    require(bool(literals) and not remainder.strip(' ,\n\r\t'), 'Unsupported computed output; provide a checked output fixture')
    return '\n'.join(json.loads(value) for value in literals)

def validate(config, receipt, source_root):
    require(config['runtime']==receipt['runtime'], 'Examples runtime differs from the site runtime')
    require(config['snapshot_commit']==receipt['source_commit'], 'Test receipt belongs to a different source revision')
    require(receipt['tests']>0 and receipt['failures']==receipt['errors']==receipt['skipped']==0, 'Example suite did not pass completely')
    require(receipt['methods'].get(config['worked_example']['method'])=='passed', 'Snippet has no passing output test')
    for name in receipt['files']:
        checked_file(source_root,name,receipt['files'])

def validate_release(config, repository, receipt, source):
    require(repository is not None, 'A checked-out examples repository is required for release')
    result=subprocess.run(['git','-C',str(repository),'rev-parse','--verify','refs/tags/'+config['tag']+'^{commit}'],capture_output=True,text=True)
    require(result.returncode==0, 'Missing examples tag: '+config['tag'])
    commit=result.stdout.strip()
    require(config.get('release_commit')==commit, 'Release tag has no approved immutable commit in examples-lock.json')
    require(config['snapshot_commit']==commit, 'Preview snapshot is not the released tag')
    for name,digest in receipt['files'].items():
        tagged=subprocess.run(['git','-C',str(repository),'show',config['tag']+':'+name],capture_output=True)
        require(tagged.returncode==0, 'File absent from examples tag: '+name)
        require(hashlib.sha256(tagged.stdout).hexdigest()==digest, 'Tag content differs from checked snapshot: '+name)
    for key in ('source_region','output_region'):
        if key not in config['worked_example']:continue
        name=config['worked_example'][key]
        file=config['worked_example']['source' if key=='source_region' else 'test']
        region((source/file).read_text(),name)

@functools.lru_cache(maxsize=1)
def load():
    config=read_json(ROOT/'examples-lock.json')
    receipt=read_json(ROOT/config['receipt'])
    source=ROOT/config['source_root']
    validate(config,receipt,source)
    if config["mode"]=="release":validate_release(config,Path(os.environ.get("FLUXTION_DOCS_EXAMPLES_CHECKOUT",ROOT/config["repository_checkout"])),receipt,source)
    return config,receipt,source

def file_link(config, path):
    if config['mode']=='release':
        return 'https://github.com/'+config['repository']+'/blob/'+config['tag']+'/'+path
    if path in config['downloads']:
        # Both implemented pages are one directory below the site root in source.
        return '../assets/examples/'+config['downloads'][path]
    return None

def footer(config, path):
    link=file_link(config,path)
    label=Path(path).name
    file=f'[{label}]({link})' if link else '`'+path+'`'
    release=config['tag'] if config['mode']=='release' else config['tag']+' checked locally at '+config['snapshot_commit'][:7]+'; publication unverified'
    return f'\nSource: {file} · Fluxtion **{config["runtime"]}** · {release}.\n'

def worked(config, receipt, source):
    example=config['worked_example']
    full_code=checked_file(source,example['source'],receipt['files'])
    code=region(full_code,example['source_region'])
    test=checked_file(source,example['test'],receipt['files'])
    if config['mode']=='release':
        # The output region must contain the complete asserted test method.
        if example.get('output_region'):test=region(test,example['output_region'])
    else:
        require(config['mode']=='private-preview', 'Unknown example build mode')
    output=expected_lines(test,example['method'],example['name'])
    if example.get('source_excerpt'):
        start,end=example['source_excerpt'];lines=code.splitlines()
        require(1<=start<=end<=len(lines), 'Excerpt is outside the marked source')
        code='\n'.join(lines[start-1:end])
    code=textwrap.dedent(code)
    details='??? info "Open the complete GroupBySample.java and its test command"\n\n'+textwrap.indent('```java\n'+full_code.rstrip()+'\n```\n\nOutput assertion command (opt-in interpreted check):\n\n```sh\n'+example['test_command']+'\n```','    ')+'\n'
    return {
        '<!-- example:groupby-source -->':'```java\n'+code.rstrip()+'\n```\n'+footer(config,example['source'])+'\n'+details,
        '<!-- example:groupby-output -->':'```text\n'+output+'\n```\n'+footer(config,example['test']),
        '<!-- example:groupby-run -->':'## Run it yourself\n\nFrom the matching checkout, follow the [catalogue prerequisites](../test/examples.md#build-and-run), then run:\n\n```sh\n'+example['command']+'\n```\n',
    }

def catalogue(config, source):
    text=(source/'EXAMPLES.md').read_text()
    rows=[]
    for line in text.splitlines():
        if not line.startswith('| ['):continue
        cells=[x.strip() for x in line.strip('|').split('|')]
        entry=re.fullmatch(r'\[([^]]+)\]\(([^)]+)\)',cells[0])
        require(entry is not None and len(cells)==4, 'Unrecognised EXAMPLES.md row')
        require(re.fullmatch(r'`example-[a-z0-9-]+`',cells[3]) is not None, 'Catalogue entry has no source region')
        tests=re.findall(r'\[([^]]+)\]\(([^)]+)\)',cells[2])
        require(bool(tests), 'Catalogue entry has no output check: '+entry[1])
        rows.append(dict(name=entry[1],path=entry[2],module=cells[1],tests=tests))
    descriptions=read_json(ROOT/'examples-topics.json')
    require({r['path'] for r in rows}==set(descriptions), 'Repository catalogue and reviewed topic map disagree')
    require(len(rows)==len({r['path'] for r in rows}), 'Duplicate catalogue entry')
    topics={}
    for row in rows:topics.setdefault(descriptions[row['path']]['topic'],[]).append(row)
    out=[]
    for topic,entries in topics.items():
        out+=['\n## '+topic,'\n| Example and check | What it shows | Rule or owner | Run it yourself |','|---|---|---|---|']
        for row in entries:
            info=descriptions[row['path']]
            link=file_link(config,row['path'])
            label='['+row['name']+']('+link+')' if link else '`'+row['name']+'`'
            fqcn=row['path'].split('/src/main/java/',1)[1].removesuffix('.java').replace('/','.')
            cmd=f'cd {row["module"]}`<br>`mvn exec:java -Dexec.mainClass={fqcn}'
            checks=', '.join('['+name+']('+file_link(config,path)+')' if file_link(config,path) else name for name,path in row['tests'])
            out.append('| '+label+'<br>Check: '+checks+' | '+info['shows'].replace('|','/')+' | '+info['rule']+' | `'+cmd+'` |')
    return '\n'.join(out)+'\n'

def render(markdown):
    if not any(m in markdown for m in ('<!-- example:', '<!-- examples:catalogue -->', '<!-- checked')):return markdown
    config,receipt,source=load()
    for marker,value in worked(config,receipt,source).items():markdown=markdown.replace(marker,value)
    markdown=markdown.replace('<!-- examples:catalogue -->',catalogue(config,source))
    if '<!-- checked' in markdown:
        spec=importlib.util.spec_from_file_location("checked_snippets",Path(__file__).with_name("checked_snippets.py"))
        checked_snippets=importlib.util.module_from_spec(spec);spec.loader.exec_module(checked_snippets)
        markdown=checked_snippets.render(markdown,config,receipt,source,(checked_file,region,footer,require))
    require('<!-- example:' not in markdown and '<!-- checked' not in markdown, 'Unknown example inclusion marker')
    return markdown

if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--preview',action='store_true',help='Check only the explicitly labelled private snapshot')
    parser.add_argument('--repository',type=Path,help='Read-only checkout containing the approved examples tag')
    args=parser.parse_args()
    config,receipt,source=load()
    if not args.preview:validate_release(config,args.repository,receipt,source)
    worked(config,receipt,source);catalogue(config,source)
    print('Private snapshot checks passed; release gate still required.' if args.preview else 'Release example checks passed.')
