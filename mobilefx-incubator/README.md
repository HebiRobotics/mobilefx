# mobilefx-incubator

`mobilefx-incubator` contains experimental services that build on `mobilefx-platform`, such as audio, Bluetooth LE, notifications, and the store. Each service has a package in `us.hebi.mobile.incubator`, and [Services](../docs/services.md#incubator) describes how to use them.

The API may change in any release. Once a shipped app uses a service and it has been tested on Android and iOS phones, the package moves to `us.hebi.mobile.<service>` in `mobilefx-platform`.

<!-- Not on Maven Central until the 0.1 release: before it these artifacts resolve only after mvn install in a checkout of this repository. -->

```xml
<dependency>
    <groupId>us.hebi.mobile</groupId>
    <artifactId>mobilefx-incubator</artifactId>
    <version>0.1.0</version>
</dependency>
```

Use the same version as `mobilefx-platform`, because this module relies on the internal package `us.hebi.mobile.platform.internal`.
