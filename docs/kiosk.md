# Kiosk mode

Kiosk mode runs a MobileFX app on a desktop machine as the whole screen of a touch panel, such as a Raspberry Pi 5 with a touch monitor. The window goes full screen and stays that way. There is no exit hint and no key that leaves full screen, and the cursor is hidden. The app has to add its own way out, as the sampler does with the Quit row in its Settings. The theme's software keyboard comes up for a tap on a text field, as it does on a phone. Escape on an attached keyboard acts as Android's back, as in the JVM preview.

Kiosk mode is a single system property, `-Dmobilefx.kiosk=true`, read when the app starts. It works the same in the JVM preview and in a desktop image, so it can be tried on a development machine first:

```
mvn compile exec:java -Dmobilefx.kiosk=true
```

## A desktop image for the panel

The `desktop` profile builds the app into an executable for the machine it is built on, with JavaFX linked in, as [Your own project](your-own-project.md) shows. For an app whose `app.name` is `MyApp`, that executable is `target/MyApp`. A panel on a Pi 5 needs a Linux aarch64 executable, so the image has to be built on the Pi itself or on another Linux aarch64 machine.

On the Pi, Raspberry Pi OS already has what native-image needs, except for the development packages of GTK and two X11 libraries required by the static link of JavaFX:

```
sudo apt-get install -y libgtk-3-dev libxtst-dev libxxf86vm-dev
```

Then, with Oracle GraalVM 25.6 for Linux aarch64 in `JAVA_HOME`, run this in the app's directory:

```
mvn -Pdesktop package
```

A Pi 5 with 8 GB can build an image, but slowly. A JavaFX app of the sampler's size takes about a quarter of an hour on the Pi, so a faster Linux aarch64 machine or container is the better build host.

## Starting it

Start the app in the panel's desktop session:

```
./target/MyApp -Dmobilefx.kiosk=true -Dprism.forceGPU=true -Dglass.gtk.uiScale=1.25
```

`-Dprism.forceGPU=true` lets JavaFX draw with the Pi's GPU. Without it, JavaFX does not recognize the Pi 5's graphics and falls back to drawing in software, which is much slower. `-Dglass.gtk.uiScale` sets the scale of the whole app, for example 1.25 on a 14 inch panel with 1920 by 1200 pixels. Kiosk mode does not set a scale, because panels differ too much for one default, so pick the scale for the panel at hand.

When the app is started over ssh, it first needs the session's display:

```
export DISPLAY=:0
```

The app gets the Android look unless `-Dmobilefx.style=ios` asks for the iOS one. In a Linux image, the host passes the panel's touches to JavaFX as touch events, with the first finger also acting as the mouse. So scrolling, pinching, and the controls' gestures work as they do on a phone. The JVM preview gets the touchscreen as a mouse.

## The software keyboard

In kiosk mode the theme's keyboard is on, unless `-Dmobilefx.keyboard=false` turns it off for a panel with a hardware keyboard. Outside kiosk mode, `-Dmobilefx.keyboard=true` turns it on, for example for a preview in a window. A hardware keyboard always types into the field as well.

<a href="graphics/kiosk-light.png">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="graphics/kiosk-dark.png">
    <img src="graphics/kiosk-light.png" width="800" alt="The sampler's Text fields page in kiosk mode on a Raspberry Pi 5 touch panel, with the software keyboard up">
  </picture>
</a>

The keys use the app's language. `-Dmobilefx.keyboard.locale` gives them a different one. It takes a language tag such as `de-CH`, the `de_CH` form used by `LANG`, or several of them separated by commas, such as `de,en`, which the globe key then cycles through:

```
./target/MyApp -Dmobilefx.kiosk=true -Dmobilefx.keyboard.locale=de-CH,fr-CH,en
```

The letters are laid out the way the theme's phone keyboard has them for each language. Examples are QWERTZ for German, AZERTY for French, and the extra letters of the Nordic languages, Spanish, and Turkish. Other languages get QWERTY.

The first press of Escape hides the keyboard, and only the second one goes back. A tap beside the field also hides the keyboard, while a tap on a button, such as the send button of a chat, leaves it up.

On the desktop and in kiosk mode, a password field does not show the character just typed, because the desktop has no system setting for it. An app can turn it on with `MobileFx.setShowPasswords(true)`.

## What the OS does

Kiosk mode makes the app fill the whole screen while it runs. Starting the app when the panel boots, restarting it after it quits, and keeping the screen from blanking are all set up in the OS, and this repository has no scripts for them. We ran the start commands above on a Pi 5 with Raspberry Pi OS and its desktop, where the app runs on X11 through Xwayland. The app's images were built in a Linux aarch64 container on another machine.
