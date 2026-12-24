# Changelog

All notable changes to this project are documented in this file. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project follows [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.1.0] - unreleased

### Added

- `mobilefx-controls`: the controls, the skins, and the Android and iOS themes
- `mobilefx-host`: _MobileApplication_, the Android activity and the iOS Swift package that start the app, the software keyboard, the safe area, and the screen reader. It also has nodes for the native camera preview, web view, video player, and map. The web view, the video player, and the map are experimental
- `mobilefx-platform`: app state, directories, permissions, settings, and the build steps that package an image. It has OS services for secure storage, the network, connectivity, sensors, camera, location, files, pictures, and browser, and a `MobileServiceException` that tells why a call failed. On a phone the default locale follows the languages declared by the app, also in apps without JavaFX
- `mobilefx-incubator`: experimental services for the store, Bluetooth, notifications, push, the microphone, and sound effects. The API may change in any release
- `META-INF/mobile/mobile-metadata.json`: the permissions, usage descriptions, native code, and Android libraries of a jar are only added to an app that uses the classes they belong to
