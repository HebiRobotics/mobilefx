# Kiosk mode

Kiosk mode runs a MobileFX app on a desktop machine as the whole screen of a touch panel, such as a Raspberry Pi 5 with a touch monitor. The window is always full screen, and the cursor is hidden. There is no exit hint and no key that leaves full screen, so the app has to add a way out. For example, the sampler has a Quit row in its Settings.

The rest works like the JVM preview. Two things work like on a phone:

- A tap on a text field opens a software keyboard drawn by JavaFX.
- The Escape key of an attached keyboard acts as the back action of Android.

Kiosk mode is a single system property, `-Dmobilefx.kiosk=true`, which is read when the app starts. It works the same in the JVM preview and in a desktop image (the app compiled ahead of time into an executable), so it can be tried on a development machine first:

```
mvn compile exec:java "-Dmobilefx.kiosk=true"
```

## A desktop image for the panel

The `desktop` profile builds the app into an executable with JavaFX linked in, as [Your own project](your-own-project.md) shows. For an app whose `app.name` is `MyApp`, that executable is `target/MyApp`.

The executable only runs on the kind of machine it was built on. A panel on a Pi 5 needs a Linux aarch64 executable, so the image has to be built on the Pi or on another Linux aarch64 machine. A Pi 5 with 8 GB can build an image, but slowly. An app of the size of the sampler takes about a quarter of an hour, so a faster Linux aarch64 machine or container is the better build host.

Raspberry Pi OS already has what native-image needs, except for the development packages of GTK and two X11 libraries. They are required for linking JavaFX statically:

```
sudo apt-get install -y libgtk-3-dev libxtst-dev libxxf86vm-dev
```

Then build the image in the directory of the app, with Oracle GraalVM 25.6 for Linux aarch64 in `JAVA_HOME`:

```
mvn -Pdesktop package
```

## Starting it

Start the app in the desktop session of the panel:

```
./target/MyApp -Dmobilefx.kiosk=true -Dprism.forceGPU=true -Dglass.gtk.uiScale=1.25
```

- `-Dprism.forceGPU=true` lets JavaFX draw with the GPU of the Pi. Without it, JavaFX does not recognize the graphics of the Pi 5 and draws in software, which is much slower.
- `-Dglass.gtk.uiScale` sets the scale of the whole app, for example 1.25 on a 14 inch panel with 1920 by 1200 pixels. Kiosk mode does not set a scale, because panels differ too much for one default.
- `-Dmobilefx.style=ios` turns on the iOS look. The default is the Android look.

When the app is started over ssh, it needs the display of the session first:

```
export DISPLAY=:0
```

In a Linux image, the touches on the panel reach JavaFX as touch events, and the first finger also acts as the mouse. Scrolling, pinching, and the gestures of the controls therefore work as they do on a phone. In the JVM preview, the touchscreen only acts as a mouse.

## The software keyboard

MobileFX can show a software keyboard drawn by JavaFX. It has the look and the layouts of the phone keyboards, but no predictions or autocorrect. In kiosk mode it is on, and `-Dmobilefx.keyboard=false` turns it off for a panel with a hardware keyboard. Outside of kiosk mode it is off, and `-Dmobilefx.keyboard=true` turns it on, for example for a preview in a window. A hardware keyboard always types into the field as well.

<a href="graphics/kiosk-light.png">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="graphics/kiosk-dark.png">
    <img src="graphics/kiosk-light.png" width="800" alt="The sampler's Text fields page in kiosk mode on a Raspberry Pi 5 touch panel, with the software keyboard up">
  </picture>
</a>

The keys use the language of the app. `-Dmobilefx.keyboard.locale` sets a different one, either as a language tag such as `de-CH` or in the form of `LANG`, such as `de_CH`. It can also be a list separated by commas, such as `de,en`. The globe key then switches between the languages:

```
./target/MyApp -Dmobilefx.kiosk=true -Dmobilefx.keyboard.locale=de-CH,fr-CH,en
```

The letters are laid out like on the phone keyboard of the selected look, for example QWERTZ for German and AZERTY for French. The Nordic languages and Spanish have their extra letters, and so does Turkish in the Android look. Languages without a special layout get QWERTY.

There are two ways to close the keyboard:

- Pressing Escape hides the keyboard. If the keyboard is already hidden, Escape goes back.
- Tapping beside the field hides the keyboard. Tapping a button does not, so for example the send button of a chat leaves it open.

A password field does not show the last typed character, because the desktop has no system setting for it. An app can turn it on with `MobileFx.setShowPasswords(true)`.

## What the OS does

Kiosk mode only makes the app fill the screen while it runs. The OS has to start the app when the panel boots, restart it after it quits, and keep the screen from blanking. This repository has no scripts for that.

The start commands above were tested on a Pi 5 with Raspberry Pi OS and its desktop, where the app runs on X11 through Xwayland. The images were built in a Linux aarch64 container on another machine.
