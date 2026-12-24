# Roboto

This directory contains Roboto, the font of the Android theme. It is included on all systems, so the Android theme looks the same on a phone, an iPhone, and the desktop. `MobileTheme` loads the three files when a theme needs them for the first time.

The iOS theme uses the system font, which is SF Pro on Apple devices. SF Pro can't be bundled for other systems, so the iOS theme uses Roboto on Android, Windows, and Linux.

The three files are the unmodified static Regular, Medium, and Bold files of Roboto 3.016, the version that Android ships. They come from `android/static` in the release archive of github.com/googlefonts/roboto-3-classic (tag v3.016, commit 5166f3d07889bf7d3732fb72e09623d7e52f862b). Roboto is licensed under the SIL Open Font License 1.1, see `OFL.txt` from the same tag. The archive can be downloaded here:

```
https://github.com/googlefonts/roboto-3-classic/releases/download/v3.016/Roboto_v3.016.zip
```

JavaFX only supports a regular and a bold font per family. Regular and Bold are therefore the family `Roboto`, and Medium is a separate family with the name `Roboto Medium`.
