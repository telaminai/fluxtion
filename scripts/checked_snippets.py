"""Include immutable, marked examples and test-derived outputs; no Java execution."""
import json,re,textwrap
from pathlib import Path

def render(markdown,config,receipt,source,helpers):
    checked_file,region,footer,require=helpers
    entries=json.loads((Path(__file__).resolve().parents[1]/'examples-entries.json').read_text())
    specs=json.loads((Path(__file__).resolve().parents[1]/'examples-snippets.json').read_text())
    def replace(match):
        kind,key=match.groups();spec=specs[key];entry=entries[spec['example']]
        full=checked_file(source,entry['source'],receipt['files'])
        code=region(full,entry['region']);testpath=spec.get('test',entry['tests'][0])
        test=checked_file(source,testpath,receipt['files']);suite=receipt['extra_suites'][testpath]
        require(suite['tests']>0 and suite['failures']==suite['errors']==suite['skipped']==0,'No passing suite for '+key)
        if kind=='checked-run':
            fqcn=entry['source'].split('/src/main/java/')[1].removesuffix('.java').replace('/','.')
            return '```sh\nmvn -pl '+entry['module']+' exec:java -Dexec.mainClass='+fqcn+'\n```'
        if kind=='checked-output':
            name=spec['case']; literal=r'"(?:\\.|[^"\\])*"'
            rows=re.findall(r'Arguments\.of\(('+literal+r'),\s*('+literal+r')\)',test)
            names=[json.loads(n) for n,v in rows]
            require(names.count(name)==1,'Missing or duplicated literal output row: '+name)
            index=names.index(name)+1
            require('exactOutput(String, String)['+str(index)+']' in suite['methods'],'No passing parameterised output case: '+name)
            method=re.search(r'void exactOutput\(String name, String expected\)\s*\{([^{}]*)\}',test)
            require(method is not None,'Missing output assertion')
            normal=''.join(method[1].split())
            require(normal in ('assertEquals(List.of(expected.split("\\\\|")),run(name));','assertEquals(List.of(expected.split("\\\\|")),AnnotatedNodeExamplesTest.run(name));'),'Changed output assertion')
            out='\n'.join(json.loads(rows[index-1][1]).split('|'))
            return '```text\n'+out+'\n```\n'+footer(config,testpath)
        if spec.get('lines'):
            start,end=spec['lines'];lines=code.splitlines()
            require(1<=start<=end<=len(lines),'Excerpt outside source marks: '+key)
            code='\n'.join(lines[start-1:end])
        result='```java\n'+textwrap.dedent(code).rstrip()+'\n```\n'+footer(config,entry['source'])
        if spec.get('full'):
            result+='\n??? info "Complete '+entry['name']+'.java"\n\n'+textwrap.indent('```java\n'+full.rstrip()+'\n```','    ')+'\n'
        return result
    return re.sub(r'<!-- (checked|checked-output|checked-run):([a-z0-9-]+) -->',replace,markdown)
