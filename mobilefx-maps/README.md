# mobilefx-maps

The platform's map in the scene: a `MapView` over MKMapView on iOS and Google's MapView on Android, with markers, circles, polylines and polygons. Experimental in 0.1: the module is new and its names may change in 0.2 without a deprecation.

An Android app brings its own Google Maps key as `com.google.android.geo.API_KEY` in its manifest, and without one, or on a phone without Play services, the map is a plain surface, as `MapView.isAvailable()` tells. On the desktop it shows `NativeView`'s placeholder. The Native Maps app of [example-sampler](../examples/example-sampler/README.md) shows the camera, markers, shapes and events.
