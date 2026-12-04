# Changelog

All notable changes to this project are documented in this file. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project follows [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.1.0] - unreleased

### Added

- `mobilefx-controls`: the controls, their skins and the Android and iOS themes
- `mobilefx-host`: `MobileApplication`, the Android activity and iOS Swift package that start the app, the keyboard, the safe area, the screen reader, and nodes for the native camera preview, web view, video player, and map (the last three are experimental)
- `mobilefx-platform`: app state and directories, permissions, settings, and the build steps that package an image. OS services for network and connectivity status, sensors, camera, location, files, pictures, and browser, and `MobileServiceException` with the reason a service call failed. On a phone the default locale follows the languages the app declares, also in apps without JavaFX
- `mobilefx-incubator`: experimental services for the store, Bluetooth, notifications, push, and microphone. Their API may change in any release
- `META-INF/mobile/mobile-metadata.json`: a jar's permissions, usage descriptions, natives, and Android libraries are only added to an app if the app uses the classes they belong to
