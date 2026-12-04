#!/usr/bin/env python3
# Fails when the pom in docs/your-own-project.md is not examples/example-hellofx/pom.xml, or that pom drifted from
# the build: its versions from the root pom, its target profiles from examples/pom.xml, and the version table above it.
# Versions and scopes in the profiles are left out, since examples/pom.xml takes them from the root pom's dependency
# management.
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
NS = {'m': 'http://maven.apache.org/POM/4.0.0'}
problems = []


def documented_pom(doc):
    block = re.search(r'^```xml\n(.*?)^```$', doc, re.M | re.S)
    if block is None:
        sys.exit('check-documented-pom.py: no xml block in docs/your-own-project.md')
    return block.group(1)


def local(tag):
    return tag.split('}')[-1]


def properties(pom):
    return {local(p.tag): (p.text or '').strip() for p in pom.findall('m:properties/*', NS)}


def plugin_versions(pom, path):
    return {p.findtext('m:artifactId', namespaces=NS): p.findtext('m:version', namespaces=NS)
            for p in pom.findall(path, NS)}


# A profile as text without comments, versions and scopes of dependencies, with the dependencies sorted
def canonical(profile):
    for dependencies in profile.iter('{%s}dependencies' % NS['m']):
        for dependency in dependencies:
            for name in ('version', 'scope'):
                for child in dependency.findall('m:' + name, NS):
                    dependency.remove(child)
        dependencies[:] = sorted(dependencies, key=lambda d: d.findtext('m:artifactId', namespaces=NS))
    # examples/pom.xml keeps its own build out with a file condition. An app's pom has src/ and drops it.
    for activation in profile.findall('m:activation', NS):
        for condition in activation.findall('m:file', NS):
            activation.remove(condition)
    # examples/pom.xml skips the sass of mobilefx-styles in its reactor, and an app's build has no mobilefx-styles
    for properties in profile.findall('m:properties', NS):
        for skip in properties.findall('m:sass.skip', NS):
            properties.remove(skip)
    for element in profile.iter():
        element.text = (element.text or '').strip()
        element.tail = ''
    return ET.tostring(profile, encoding='unicode')


doc = (ROOT / 'docs' / 'your-own-project.md').read_text(encoding='utf-8').replace('\r\n', '\n')
app_text = (ROOT / 'examples' / 'example-hellofx' / 'pom.xml').read_text(encoding='utf-8')
if documented_pom(doc).split() != app_text.split():
    problems.append('the pom is not examples/example-hellofx/pom.xml')
app = ET.fromstring(app_text)
root = ET.parse(ROOT / 'pom.xml').getroot()
examples = ET.parse(ROOT / 'examples' / 'pom.xml').getroot()

root_properties = properties(root)
root_properties['mobile.version'] = root.findtext('m:version', namespaces=NS)
for name, value in properties(app).items():
    if name in root_properties and root_properties[name] != value:
        problems.append(f'property {name} is {value}, the root pom has {root_properties[name]}')
# hellofx has no parent, so versions:set on the root does not reach its version
app_version = app.findtext('m:version', namespaces=NS)
if app_version != root_properties['mobile.version']:
    problems.append(f'version is {app_version}, the root pom has {root_properties["mobile.version"]}')

managed = plugin_versions(root, 'm:build/m:pluginManagement/m:plugins/m:plugin')
for artifact, version in plugin_versions(app, 'm:build/m:plugins/m:plugin').items():
    if artifact in managed and managed[artifact] != version:
        problems.append(f'plugin {artifact} is {version}, the root pom has {managed[artifact]}')

app_profiles = {p.findtext('m:id', namespaces=NS): p for p in app.findall('m:profiles/m:profile', NS)}
for profile in examples.findall('m:profiles/m:profile', NS):
    name = profile.findtext('m:id', namespaces=NS)
    if name not in app_profiles:
        problems.append(f'profile {name} of examples/pom.xml is missing')
    elif canonical(app_profiles[name]) != canonical(profile):
        problems.append(f'profile {name} differs from examples/pom.xml')

# | What | `property` or version of the plugin | value |
for what, where, value in re.findall(r'^\| (.+?) \| (.+?) \| (.+?) \|$', doc, re.M):
    property_name = re.fullmatch(r'`([\w.]+)`', where)
    if property_name and property_name.group(1) in root_properties:
        expected = root_properties[property_name.group(1)]
    elif where == 'version of the plugin' and what.strip('`') in managed:
        expected = managed[what.strip('`')]
    else:
        continue
    if value != expected:
        problems.append(f'table row {what} says {value}, the root pom has {expected}')

for problem in problems:
    print('docs/your-own-project.md pom: ' + problem, file=sys.stderr)
if problems:
    sys.exit(1)
print(f'docs/your-own-project.md pom is examples/example-hellofx/pom.xml and matches pom.xml and examples/pom.xml ({len(app_profiles)} profiles)')
