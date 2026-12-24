#!/usr/bin/env python3
# Fails when examples/example-hellofx/pom.xml, the pom that apps copy, differs from the rest of the build. The versions
# have to match the root pom, and the target profiles have to match examples/pom.xml.
# Versions and scopes in the profiles are not compared, because examples/pom.xml takes them from the dependency
# management of the root pom.
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
NS = {'m': 'http://maven.apache.org/POM/4.0.0'}
problems = []


def local(tag):
    return tag.split('}')[-1]


def properties(pom):
    return {local(p.tag): (p.text or '').strip() for p in pom.findall('m:properties/*', NS)}


def plugin_versions(pom, path):
    return {p.findtext('m:artifactId', namespaces=NS): p.findtext('m:version', namespaces=NS)
            for p in pom.findall(path, NS)}


# A profile as text with sorted dependencies, without comments and without the versions and scopes of the dependencies
def canonical(profile):
    for dependencies in profile.iter('{%s}dependencies' % NS['m']):
        for dependency in dependencies:
            for name in ('version', 'scope'):
                for child in dependency.findall('m:' + name, NS):
                    dependency.remove(child)
        dependencies[:] = sorted(dependencies, key=lambda d: d.findtext('m:artifactId', namespaces=NS))
    # In examples/pom.xml a file condition keeps the profile inactive in that pom. The pom of an app doesn't need it.
    for activation in profile.findall('m:activation', NS):
        for condition in activation.findall('m:file', NS):
            activation.remove(condition)
    # examples/pom.xml skips the sass build of mobilefx-styles, which is not part of the build of an app
    for properties in profile.findall('m:properties', NS):
        for skip in properties.findall('m:sass.skip', NS):
            properties.remove(skip)
    for element in profile.iter():
        element.text = (element.text or '').strip()
        element.tail = ''
    return ET.tostring(profile, encoding='unicode')


app_text = (ROOT / 'examples' / 'example-hellofx' / 'pom.xml').read_text(encoding='utf-8')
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

for problem in problems:
    print('examples/example-hellofx/pom.xml: ' + problem, file=sys.stderr)
if problems:
    sys.exit(1)
print(f'examples/example-hellofx/pom.xml matches pom.xml and examples/pom.xml ({len(app_profiles)} profiles)')
