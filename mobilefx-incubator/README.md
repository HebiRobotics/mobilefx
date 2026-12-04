# mobilefx-incubator

This module holds experimental services on top of `mobilefx-platform`, each in a package under `us.hebi.mobile.incubator`. Their API may change in any release. A package moves to `us.hebi.mobile.<service>` in `mobilefx-platform` once a shipped app uses it and it has been tested on Android and iOS phones.

Use the same version as `mobilefx-platform`, since this module uses the platform's internal package `us.hebi.mobile.platform.internal`.

<!-- Not on Maven Central until the 0.1 release: before it these artifacts resolve only after mvn install in a checkout of this repository. -->

```xml
<dependency>
    <groupId>us.hebi.mobile</groupId>
    <artifactId>mobilefx-incubator</artifactId>
    <version>0.1.0</version>
</dependency>
```
