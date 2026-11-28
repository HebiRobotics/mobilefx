# mobilefx-media

Audio and video in the scene: a `MediaPlayer` over AVPlayer on iOS and Media3's ExoPlayer on Android, and a `MediaView` that shows its video. Experimental in 0.1: the module is new and its names may change in 0.2 without a deprecation.

A source is a URI with a scheme, a file, an http or https URL of a progressive file or HLS, or a classpath resource, and both systems block cleartext http unless the app allows it. On the desktop the player plays nothing and the view shows `NativeView`'s placeholder. The Video page of [example-sampler](../examples/example-sampler/README.md) shows it.
