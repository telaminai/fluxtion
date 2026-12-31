"""Generate the API index's named links from the pinned published Javadoc."""
from html import escape, unescape
from pathlib import Path
from urllib.parse import quote
from zipfile import ZipFile
import argparse
import hashlib
import json
import re

ROOT = Path(__file__).resolve().parents[1]
START, END = '<!-- api-index:start -->', '<!-- api-index:end -->'
# Select useful families here; signatures and their anchors always come from the jar.
FAMILIES = [
    ('Subscriptions', [('DataFlowBuilder', 'subscribe subscribeToSignal subscribeToFeed subscribeToNode subscribeToNodeProperty subscribeToIntSignal subscribeToDoubleSignal subscribeToLongSignal')], '[Build a flow](../build/dataflow.md)'),
    ('Transform and observe', [('FlowBuilder', 'map'), ('AbstractFlowBuilder', 'mapToInt mapToDouble mapToLong push peek console sink notify')], '[Build a flow](../build/dataflow.md), [console tokens](console.md)'),
    ('Select', [('AbstractFlowBuilder', 'filter filterByProperty'), ('Predicates', 'hasChangedFilter hasMapChanged')], '[Trigger controls](../build/trigger-controls.md), [limits](limits.md)'),
    ('Combine and flatten', [('DataFlowBuilder', 'merge mergeMap mergeMapToNode mapBiFunction multiJoin'), ('FlowBuilder', 'flatMap flatMapFromArray flatMapFromIterator')], '[Combine](../build/combine.md), [ordering](../releases/merge-and-flatmap.md)'),
    ('Stateful reduction', [('FlowBuilder', 'aggregate'), ('Aggregates', ''), ('Collectors', '')], '[Group and aggregate](../build/groups.md)'),
    ('Keyed values', [('FlowBuilder', 'groupBy groupByToList groupByToSet groupByFields'), ('GroupByFlowBuilder', 'mapValues filterValues changedKeyValues changes reduceValues mapKeys mapEntries deleteByKey deleteByValue')], '[Group and aggregate](../build/groups.md)'),
    ('Join', [('JoinFlowBuilder', 'innerJoin leftJoin rightJoin outerJoin')], '[Keyed operations](#keyed-operations)'),
    ('Window', [('FlowBuilder', 'tumblingAggregate slidingAggregate slidingAggregateByCount groupByTumbling groupByTumblingEventTime groupBySliding')], '[Windows](../build/windows.md) · [Five-second grouped sum](../build/groups.md#sum-each-key-over-a-time-window)'),
    ('Timing controls', [('AbstractFlowBuilder', 'updateTrigger publishTrigger publishTriggerOverride resetTrigger')], '[Trigger controls](../build/trigger-controls.md)'),
    ('Defaults and names', [('FlowBuilder', 'defaultValue lookup'), ('AbstractFlowBuilder', 'id')], '[Choose a construct](../build/choose-a-construct.md)'),
    ('Primitive results', [('IntFlowBuilder', 'mapToObj box'), ('DoubleFlowBuilder', 'mapToObj box'), ('LongFlowBuilder', 'mapToObj box')], '[Build a flow](../build/dataflow.md)'),
    ('Bridge to a node', [('FlowBuilder', 'flowSupplier mapFromSupplier'), ('DataFlowBuilder', 'subscribeToNode')], '[Combine](../build/combine.md)'),
    ('Build the processor', [('FlowDataSupplier', 'build')], '[Hosted generation and AOT](../build/compile.md)'),
    ('Runtime entry', [('DataFlow', 'onEvent bufferEvent triggerCalculation runInEventCycle')], '[Events](../run/events.md)'),
    ('Host bindings', [('DataFlow', 'addSink removeSink publishSignal getExportedService registerService getNodeById setUnKnownEventHandler')], '[Services](../build/services.md), [embedding](../run/embedding.md)'),
]


def render():
    lock = json.loads((ROOT / 'javadoc-lock.json').read_text())
    classes = {}
    for entry in lock['artifacts']:
        if entry['version'] != '1.3.0':
            continue
        archive = ROOT / 'build-reports/javadoc' / entry['url'].rsplit('/', 1)[1]
        if hashlib.sha256(archive.read_bytes()).hexdigest() != entry['sha256']:
            raise ValueError('Javadoc digest changed')
        with ZipFile(archive) as jar:
            for path in jar.namelist():
                if path.startswith('com/') and path.endswith('.html') and '/class-use/' not in path:
                    html = jar.read(path).decode()
                    if 'content="declaration:' in html:
                        name = Path(path).stem
                        classes.setdefault(name, []).append((entry, path, html))
    used = set()

    def identity(name):
        matches = classes.get(name, [])
        if len(matches) != 1:
            raise ValueError(f'Missing or ambiguous class: {name}')
        return matches[0]

    def link(name, method=None):
        entry, path, html = identity(name)
        used.add(name)
        url = '../../' + entry['destination'] + '/' + path
        label = method or name
        if method:
            ids = [unescape(value) for value in re.findall(r'\bid="([^"]+)"', html)]
            anchors = [value for value in ids if value.startswith(method + '(')]
            if not anchors:
                raise ValueError(f'No published method {name}.{method}')
            url += '#' + quote(anchors[0], safe='.,')
            if name in ('Predicates', 'IntFlowBuilder', 'DoubleFlowBuilder', 'LongFlowBuilder'):
                label = name + '.' + method
        return '<a href="' + escape(url, quote=True) + '"><code>' + label + '</code></a>'

    lines = [START, '', '| Operation family | Entry points to look up | Guide |', '|---|---|---|']
    for family, groups, guide in FAMILIES:
        links = [link(name, method or None) for name, methods in groups for method in (methods.split() or [''])]
        lines.append('| ' + family + ' | ' + ', '.join(links) + ' | ' + guide + ' |')
    lines += ['', '## Classes and source', '', '| Class | API and source |', '|---|---|']
    for name in sorted(used):
        entry, path, html = identity(name)
        source = entry['artifact'] + '/src/main/java/' + path.removesuffix('.html') + '.java'
        if source not in lock['source']['files']:
            raise ValueError('Pin the tagged source before adding a class: ' + source)
        url = lock['source']['repository'] + '/blob/' + lock['source']['ref'] + '/' + source
        javadoc = link(name).replace('<code>' + name + '</code>', 'Javadoc')
        lines.append(f'| `{name}` | {javadoc} · [Source]({url}) |')
    return '\n'.join(lines + ['', END])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--write', action='store_true')
    args = parser.parse_args()
    page = ROOT / 'docs-site/reference/dataflow.md'
    text = page.read_text()
    expected = render()
    if START not in text or END not in text:
        raise ValueError('Missing API index boundaries')
    updated = text[:text.index(START)] + expected + text[text.index(END) + len(END):]
    if args.write:
        page.write_text(updated)
    elif updated != text:
        raise ValueError('API index differs from pinned Javadoc; run sync_api_index.py --write')
    print('API index agrees with the pinned published class and method names.')


if __name__ == '__main__':
    main()
