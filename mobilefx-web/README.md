# mobilefx-web

A web page in the scene: a `WebView` over WKWebView on iOS and Android's WebView, which is also its own engine, with the page's history, scripts, dialogs, downloads and permissions. Experimental in 0.1: the module is new and its names may change in 0.2 without a deprecation.

Cleartext http is up to the app, through `android:usesCleartextTraffic` or a network security config on Android and `NSAppTransportSecurity` in the `Info.plist` on iOS. On the desktop it shows `NativeView`'s placeholder and loads nothing. The Browse and Hybrid Web View pages of [example-sampler](../examples/example-sampler/README.md) show it.
