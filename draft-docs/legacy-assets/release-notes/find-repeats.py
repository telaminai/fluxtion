"""find-repeats.py <generated .java files>: report exported service methods that make the same call twice.

A call is compared whole, with its arguments: n5.pu(n0) and n5.pu(n1) are different calls (one listener told about
two parents), n5.pu(n0) twice is a repeat.

Java names may contain '$' (a node named desk$net gives `isDirty_desk$net = desk$net.calc();`). Earlier copies of
this script matched names with \\w only, which has no '$', so such calls, and service methods with '$' in their
name, were silently skipped and their repeats never reported.

Exit status: 0 when nothing is reported, 1 when at least one repeat is reported, 2 on a usage error."""
import re, sys

NAME = r'[\w$]+'
call = re.compile(r'^\s*(?:' + NAME + r' = )?(' + NAME + r'\.' + NAME + r'\(.*\));\s*$')
signature = re.compile(r'\s*public \S+ (' + NAME + r'\(.*\))\s*\{')

if len(sys.argv) < 2:
    print(__doc__, file=sys.stderr)
    sys.exit(2)
found = 0
for path in sys.argv[1:]:
    src = open(path, encoding='utf-8').read()
    s, e = src.find('//EXPORTED SERVICE FUNCTIONS - START'), src.find('//EXPORTED SERVICE FUNCTIONS - END')
    if s < 0:
        continue
    method, seen = None, {}
    for line in src[s:e].splitlines():
        m = signature.match(line)
        if m:
            method, seen = m.group(1), {}
            continue
        c = call.match(line)
        if method and c and not c.group(1).startswith('typedEvent.'):
            k = c.group(1)
            seen[k] = seen.get(k, 0) + 1
            if seen[k] == 2:
                found += 1
                print(f'{path}: {method} calls {k} more than once')
sys.exit(1 if found else 0)
