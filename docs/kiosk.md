# Kiosk mode

Kiosk mode runs a MobileFX app on a desktop machine as the whole screen of a touch panel, such as a Raspberry Pi 5 with a touch monitor. The window goes full screen and stays there, with no exit hint and no key that leaves it, and the cursor is hidden. An app adds its own way out, as the sampler's Quit row in Settings does. The theme's software keyboard comes up for a tap on a text field, as it does on a phone, and Escape on an attached keyboard is Android's back, as in the JVM preview.

It is one system property, `-Dmobilefx.kiosk=true`, read when the app starts. It works in the JVM preview and in a desktop image alike, so it can be tried on a development machine first:

```
mvn compile exec:java -Dmobilefx.kiosk=true
```

## A desktop image for the panel

The `desktop` profile builds the app into an executable for the machine it is built on, `target/MyApp` for an app whose `app.name` is `MyApp`, with JavaFX linked in, as [Your own project](your-own-project.md) shows. A panel on a Pi 5 needs a Linux aarch64 executable, so the image is built on the Pi itself or on another Linux aarch64 machine.

On the Pi, Raspberry Pi OS has what native-image needs apart from the development packages of GTK and two X11 libraries, which the static link of JavaFX asks for:

```
sudo apt-get install -y libgtk-3-dev libxtst-dev libxxf86vm-dev
```

Then, with Oracle GraalVM 25.6 for Linux aarch64 in `JAVA_HOME`, in the app's directory:

```
mvn -Pdesktop package
```

A Pi 5 with 8 GB builds an image, but slowly. A JavaFX app of the sampler's size takes on the order of a quarter of an hour there, so a faster Linux aarch64 machine or container is the better build host.

## Starting it

On the panel's desktop session:

```
./target/MyApp -Dmobilefx.kiosk=true -Dprism.forceGPU=true -Dglass.gtk.uiScale=1.25
```

`-Dprism.forceGPU=true` lets JavaFX draw with the Pi's GPU. Without it JavaFX does not recognize the Pi 5's graphics and falls back to drawing in software, which is much slower. `-Dglass.gtk.uiScale` is the scale of the whole app, 1.25 on a 14 inch panel of 1920 by 1200 pixels. Kiosk mode sets none, since panels differ too much for one default, so pick the scale for the panel at hand.

Started over ssh, the app needs the session's display first:

```
export DISPLAY=:0
```

The app gets the Android look unless `-Dmobilefx.style=ios` asks for the iOS one. In a Linux image the host hands the panel's touches to JavaFX as touches, with the first finger also as the mouse, so scrolling, pinching and the controls' gestures work as on a phone. The JVM preview gets the touchscreen as a mouse.

## The software keyboard

In kiosk mode the theme's keyboard is on, unless `-Dmobilefx.keyboard=false` turns it off for a panel that has a hardware keyboard. `-Dmobilefx.keyboard=true` turns it on outside kiosk mode, for a preview in a window. A hardware keyboard always types into the field as well.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="graphics/kiosk-dark.png">
  <img src="graphics/kiosk-light.png" width="800" alt="The sampler's Text fields page in kiosk mode on a Raspberry Pi 5 touch panel, with the software keyboard up">
</picture>

The keys take the app's language. `-Dmobilefx.keyboard.locale` gives them another, as a language tag such as `de-CH` or the `de_CH` of `LANG`, or several separated by commas, `de,en` for example, which the globe key cycles:

```
./target/MyApp -Dmobilefx.kiosk=true -Dmobilefx.keyboard.locale=de-CH,fr-CH,en
```

The letters are laid out as the theme's phone keyboard has them for the language, such as German's QWERTZ, French's AZERTY or the extra letters of the Nordic languages, Spanish and Turkish, with QWERTY for the others.

Escape first puts the keyboard down, and only the next one goes back. A tap beside the field puts it down too, while a tap on a button, such as a chat's send, leaves it up.

A password field does not show the character just typed on the desktop and in kiosk mode, since there is no system setting for it there. An app turns it on with `MobileFx.setShowPasswords(true)`.

## What the OS does

Kiosk mode makes the app the whole screen while it runs. Starting it when the panel boots, restarting it after it quits and keeping the screen from blanking are set up in the OS, and this repository has no scripts for them. The start commands above were run on a Pi 5 with Raspberry Pi OS and its desktop, where the app runs on X11 through Xwayland. Its images were built in a Linux aarch64 container on another machine.
