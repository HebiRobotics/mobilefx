# Roboto

The Android theme's font, included on all systems. `MobileTheme` loads the three files the first time the Android theme is used, so the Android theme looks the same on a phone, an iPhone, and the desktop. The iOS theme uses the system font, which is SF Pro on Apple devices. SF Pro cannot be bundled for other systems, so the iOS theme uses this Roboto on Android, Windows, and Linux, where `MobileTheme` loads it as well.

The three files are the unmodified static Regular, Medium, and Bold files of Roboto 3.016 that Android ships, from `android/static` in the release archive of github.com/googlefonts/roboto-3-classic (tag v3.016, commit 5166f3d07889bf7d3732fb72e09623d7e52f862b). Roboto is licensed under the SIL Open Font License 1.1, see `OFL.txt` from the same tag.

```
https://github.com/googlefonts/roboto-3-classic/releases/download/v3.016/Roboto_v3.016.zip
```

JavaFX only supports a regular and a bold font per family, so Regular and Bold make up the family `Roboto`, and Medium is a separate family, `Roboto Medium`.
