#!/usr/bin/env python3
# Fails when a JavaFX member that a GraalVM substitution replaces or aliases changed after the substitution was written.
# jfx-substitutions.txt has a hash of the code of each such member, and the JavaFX version of the hashes. The check
# compares the hashes with the javafx-graphics sources for openjfx.version in the root pom. After an update of JavaFX it
# prints how each changed member differs between the two versions. Once the substitutions are up to date, --update
# rewrites the file.
import difflib
import hashlib
import re
import sys
import tempfile
import urllib.error
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
LOCK = Path(__file__).resolve().parent / 'jfx-substitutions.txt'
# The mirror of Google is the fallback, because Central sometimes returns 429 to the hosted runners
CENTRAL = ('https://repo1.maven.org/maven2', 'https://maven-central.storage-download.googleapis.com/maven2')
JAVAFX = re.compile(r'(javafx|com\.sun\.(javafx|glass|prism|scenario))\.')


# The source with spaces instead of comments, and a copy where the literals are blank as well. Both keep every offset.
def strip(source):
    code, masked = list(source), list(source)
    i, n = 0, len(source)
    while i < n:
        if source.startswith('//', i) or source.startswith('/*', i):
            line = source[i + 1] == '/'
            end = source.find('\n' if line else '*/', i + 2)
            end = n if end < 0 else end if line else end + 2
            for j in range(i, end):
                if source[j] != '\n':
                    code[j] = masked[j] = ' '
            i = end
        elif source[i] in '"\'':
            quote = '"""' if source.startswith('"""', i) else source[i]
            j = i + len(quote)
            while j < n and not source.startswith(quote, j):
                j += 2 if source[j] == '\\' else 1
            for k in range(i + len(quote), j):
                if source[k] != '\n':
                    masked[k] = ' '
            i = j + len(quote)
        else:
            i += 1
    return ''.join(code), ''.join(masked)


# The members of the type body that opens at masked[brace], as (header, start, end)
def members(masked, brace):
    result, depth, start, header = [], 1, brace + 1, None
    for i in range(brace + 1, len(masked)):
        c = masked[i]
        if c == '{':
            if depth == 1:
                header = masked[start:i]
            depth += 1
        elif c == '}':
            depth -= 1
            if depth == 0:
                break
            if depth == 1:
                result.append((header, start, i + 1))
                start = i + 1
        elif c == ';' and depth == 1:
            result.append((masked[start:i], start, i + 1))
            start = i + 1
    return result


def without_annotations(header):
    return re.sub(r'@\s*[\w.]+(\s*\(([^()]|\([^()]*\))*\))?', ' ', header)


# ('type' | 'method' | 'field', names) of a member header
def declared(header):
    header = without_annotations(header)
    while re.search(r'<[^<>]*>', header):
        header = re.sub(r'<[^<>]*>', ' ', header)
    kind = re.search(r'\b(class|interface|enum|record)\s+(\w+)', header)
    if kind:
        return 'type', [kind.group(2)]
    head = header.split('=')[0]
    method = re.search(r'(\w+)\s*\(', head)
    if method:
        return 'method', [method.group(1)]
    return 'field', re.findall(r'(\w+)\s*(?:\[\s*\]\s*)*(?:,|$)', head.strip())


# {(class name, member): file} for every @Alias and @Substitute in a @TargetClass of a JavaFX class
def substitutions():
    result = {}
    for file in sorted(ROOT.glob('**/src/main/java/**/*.java')):
        source = file.read_text(encoding='utf-8')
        if '@TargetClass' not in source:
            continue
        code, masked = strip(source)
        imports = {name.rsplit('.', 1)[-1]: name for name in re.findall(r'^import\s+([\w.]+);', code, re.M)}
        for target in re.finditer(r'@TargetClass\s*\(\s*(?:className\s*=\s*"([\w.$]+)"|(\w+)\.class)', code):
            class_name = target.group(1) or imports.get(target.group(2), '')
            if not JAVAFX.match(class_name):
                continue
            brace = masked.index('{', target.end())
            alias_name = re.search(r'\b(?:class|interface)\s+(\w+)', masked[target.end():brace]).group(1)
            for header, start, end in members(masked, brace):
                if not re.search(r'@(Alias|Substitute)\b', header):
                    continue
                kind, names = declared(header)
                for name in names:
                    if kind == 'method' and name == alias_name:
                        name = class_name.rsplit('.', 1)[-1]
                    key = f'{name}()' if kind == 'method' else name
                    result[(class_name, key)] = file.relative_to(ROOT).as_posix()
    return result


def sources_jar(version, work):
    name = f'javafx-graphics-{version}-sources.jar'
    path = Path.home() / '.m2' / 'repository' / 'org' / 'openjfx' / 'javafx-graphics' / version / name
    if not path.is_file():
        path = Path(work) / name
        for attempt, central in enumerate(CENTRAL):
            try:
                urllib.request.urlretrieve(f'{central}/org/openjfx/javafx-graphics/{version}/{name}', path)
                break
            except urllib.error.HTTPError:
                if attempt == len(CENTRAL) - 1:
                    raise
    return zipfile.ZipFile(path)


# {member: code} of the members of a JavaFX class listed by the keys, all overloads of a method together
def originals(jar, class_name, keys):
    source = jar.read(class_name.replace('.', '/') + '.java').decode('utf-8')
    code, masked = strip(source)
    simple = class_name.rsplit('.', 1)[-1]
    declaration = re.search(r'\b(class|interface|enum)\s+' + simple + r'\b', masked)
    found = {}
    for header, start, end in members(masked, masked.index('{', declaration.end())):
        kind, names = declared(header)
        for name in names:
            key = f'{name}()' if kind == 'method' else name
            if key in keys:
                found.setdefault(key, []).append('\n'.join(line.rstrip() for line in code[start:end].splitlines()
                                                           if line.strip()))
    if f'{simple}()' in keys and f'{simple}()' not in found:
        found[f'{simple}()'] = ['// the default constructor']
    missing = set(keys) - found.keys()
    if missing:
        sys.exit(f'check-jfx-substitutions.py: {class_name} has no {", ".join(sorted(missing))}')
    return {key: '\n'.join(parts) for key, parts in found.items()}


def digest(code):
    return hashlib.sha256(' '.join(code.split()).encode('utf-8')).hexdigest()[:16]


def current(version, work):
    targets = substitutions()
    jar = sources_jar(version, work)
    by_class = {}
    for class_name, key in targets:
        by_class.setdefault(class_name, set()).add(key)
    return {(class_name, key): code
            for class_name, keys in by_class.items()
            for key, code in originals(jar, class_name, keys).items()}, targets


def main():
    pom = (ROOT / 'pom.xml').read_text(encoding='utf-8')
    version = re.search(r'<openjfx.version>(.*?)</openjfx.version>', pom).group(1)
    with tempfile.TemporaryDirectory() as work:
        members_now, targets = current(version, work)
        hashes = {key: digest(code) for key, code in members_now.items()}
        classes = len({class_name for class_name, _ in hashes})
        if '--update' in sys.argv:
            lines = [f'# javafx-graphics members that the substitutions replace or alias, written by '
                     f'check-jfx-substitutions.py --update', f'openjfx {version}']
            lines += [f'{class_name} {key} {hashes[(class_name, key)]}' for class_name, key in sorted(hashes)]
            LOCK.write_text('\n'.join(lines) + '\n', encoding='utf-8', newline='\n')
            print(f'{LOCK.name}: {len(hashes)} members of {classes} classes at JavaFX {version}')
            return

        locked_version, locked = None, {}
        for line in LOCK.read_text(encoding='utf-8').splitlines():
            if line.startswith('openjfx '):
                locked_version = line.split()[1]
            elif line and not line.startswith('#'):
                class_name, key, value = line.split()
                locked[(class_name, key)] = value

        problems = []
        for key in sorted(hashes.keys() - locked.keys()):
            problems.append(f'{key[0]} {key[1]} is substituted in {targets[key]} but not in {LOCK.name}')
        for key in sorted(locked.keys() - hashes.keys()):
            problems.append(f'{key[0]} {key[1]} is in {LOCK.name} but no longer substituted')
        changed = sorted(key for key in hashes.keys() & locked.keys() if hashes[key] != locked[key])
        for key in changed:
            problems.append(f'{key[0]} {key[1]} changed between JavaFX {locked_version} and {version}, '
                            f'check {targets[key]}')
        if changed and locked_version != version:
            members_then, _ = current(locked_version, work)
            for key in changed:
                sys.stdout.writelines(difflib.unified_diff(
                    members_then[key].splitlines(True), members_now[key].splitlines(True),
                    f'{key[0]} {key[1]} {locked_version}', f'{key[0]} {key[1]} {version}'))
                print()
        for problem in problems:
            print('check-jfx-substitutions.py: ' + problem, file=sys.stderr)
        if problems:
            print(f'check-jfx-substitutions.py: once the substitutions are up to date, run it with --update',
                  file=sys.stderr)
            sys.exit(1)
        print(f'{len(hashes)} substituted members of {classes} JavaFX classes unchanged at JavaFX {version}')


main()
