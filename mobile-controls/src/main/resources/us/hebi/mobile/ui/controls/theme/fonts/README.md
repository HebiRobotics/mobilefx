# Roboto

The Android theme's font for systems that do not have it, an iPhone or a desktop. `MobileTheme` loads the three files the first time the Android theme is asked for, except on Android, where the system's Roboto stays in use.

They are the static Regular, Medium and Bold of Roboto 3.016 as Android ships them, unchanged, from `android/static` of the release archive of github.com/googlefonts/roboto-3-classic (tag v3.016, commit 5166f3d07889bf7d3732fb72e09623d7e52f862b). Roboto is licensed under the SIL Open Font License 1.1, see `OFL.txt` from the same tag.

```
https://github.com/googlefonts/roboto-3-classic/releases/download/v3.016/Roboto_v3.016.zip
```

JavaFX knows a regular and a bold font per family, so Regular and Bold make up the family `Roboto` and Medium is a family of its own, `Roboto Medium`.
