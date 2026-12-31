from pathlib import Path
import json,re,hashlib
root=Path(__file__).resolve().parents[1];p=root;d=p/'docs-site'
pins={'fluxtion-runtime':'1.3.0','fluxtion-builder':'1.2.0','fluxtion-builder-api':'1.3.0','fluxtion-bom':'1.2.0','fluxtion-maven-plugin':'1.3.5'}
versions=(d/'reference/versions.md').read_text()
for artifact,version in pins.items():assert f'`com.telamin.fluxtion:{artifact}` | **{version}**' in versions,artifact
assert '| Fluxtion compiler | **1.2.0**' in versions
lock=json.loads((p/'examples-lock.json').read_text());receipt=json.loads((p/lock['receipt']).read_text())
assert lock['runtime']==receipt['runtime']=='1.2.0'  # the catalogue is historical, not the current BOM
assert lock['mode']=='release' and lock['tag_publication_verified']
assert lock['release_commit']==lock['snapshot_commit']==receipt['source_commit']
rootpom=(p/lock['source_root']/'pom.xml').read_text()
assert '<fluxtion.bom.version>1.1.0</fluxtion.bom.version>' in rootpom
assert '<fluxtion.maven-plugin.version>1.3.5</fluxtion.maven-plugin.version>' in rootpom
api=(d/'reference/dataflow.md').read_text()
assert '/api/1.3.0/builder-api/' in api and '/api/1.3.0/runtime/' in api
javadoc=json.loads((p/'javadoc-lock.json').read_text())
assert javadoc['source']['ref']=='v1.3.0'
assert javadoc['source']['commit']=='6d4c6b96cab1cce6b22eee4d277c4cf94364221b'
assert sorted((entry['artifact'],entry['version']) for entry in javadoc['artifacts'])==sorted(
 (artifact,version) for artifact in ['fluxtion-builder-api','fluxtion-runtime'] for version in ['1.2.0',pins[artifact]])
for entry in javadoc['artifacts']:
 assert entry['url'].endswith('/{artifact}/{version}/{artifact}-{version}-javadoc.jar'.format(**entry))
 assert entry['destination']=='api/'+entry['version']+'/'+entry['artifact'].removeprefix('fluxtion-')
from xml.etree import ElementTree as ET
public=json.loads((p/'public-inputs/manifest.json').read_text())
for key in ['current-first-pom','current-staged-pom']:
 item=public[key]
 path=p/'public-inputs'/item['file']
 assert path.read_bytes()==(d/'assets/examples/1.3.0'/path.name).read_bytes()
 assert '<!-- public-code:'+key+' -->' in (d/'build/existing-maven.md').read_text()
 pom=ET.parse(path)
 deps={n.findtext('{*}artifactId'):n.findtext('{*}version') for n in pom.findall('.//{*}dependency')+pom.findall('.//{*}plugin')}
 for name in ['fluxtion-runtime','fluxtion-builder','fluxtion-maven-plugin']:
  assert deps[name]==pins[name],(name,path)
signin=(d/'build/sign-in.md').read_text();assert 'fluxtion-maven-plugin:1.3.5:login' in signin
for folder in ['start','build','run','observe','test']:
 for file in (d/folder).rglob('*.md'):
  assert 'fluxtion-maven-plugin:1.3.4:login' not in file.read_text(),file
manual=(d/'start/by-hand.md').read_text();assert '../test/evidence.md#java-scaffold' in manual
evidence=(d/'test/evidence.md').read_text();assert '**1.1.4**' in evidence and '**1.0.92**' in evidence and '29 December 2026' in evidence
assert '| Mongoose | **1.4.0**' in versions
assert '| Mongoose plugins managed by the BOM | **1.4.1**' in versions
assert '../reference/versions.md#current-documentation-baseline' in (d/'run/mongoose.md').read_text()
assert '1.42.3' in versions
perf=(d/'reference/performance.md').read_text();assert '9 September 2026' in perf and 'Apple M4' in perf and 'not measurements of the current runtime 1.3.0' in perf
spring=(d/'build/spring.md').read_text();assert '**v1.2.0-docs.3**' in spring and '**1.2.0**' in spring
first=(d/'start/first-processor.md').read_text();assert '**1.2.0**' in first and '**1.1.0**' in first and '**1.3.5**' in first
report=dict(pins=pins,compiler='1.2.0',mongoose='1.4.0',mongoose_managed_plugins='1.4.1',analyser_capture='1.42.3',examples_tag=lock['tag'],examples_commit=lock['release_commit'],historical_exceptions=['Examples, Spring and first processor: runtime 1.2.0, builder 1.1.0', 'Java starter trial: runtime/Mongoose 1.1.4, builder/BOM 1.0.92','Thermostat capture: producer versions unidentified; not a current release result','Performance: 9 September 2026 conditions; no new release timings'],checks='passed; offline source/pin consistency, not external link availability')
(root/'build-reports').mkdir(exist_ok=True)
(root/'build-reports/VERSION-CHECKS.json').write_text(json.dumps(report,indent=2)+'\n');print(json.dumps(report,indent=2))
