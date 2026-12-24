# example-sampler-assets

This module contains the HEBI files shown by the sampler: pictures of robots and actuators, the photos of the Gallery, a video clip, a 3D model of the T8 actuator, previews of the map, and the product pictures of the Shop. They are in `src/main/resources/us/hebi/mobilefx/sampler`, at the paths where the sampler classes load them.

This is the only part of the sampler that is not under the Apache License. The files are copyright HEBI Robotics and have a separate [LICENSE](LICENSE), which lets anyone build and run the sampler with them. The module is never published.

## Robots and actuators (`photos/`)

These are HEBI pictures of robots and actuators, scaled down for the sampler:

| Picture | Source |
|---|---|
| Tready, Maggie, and Rosie | docs.hebi.us/hardware.html |
| Daisy | hebirobotics.com/robot-kits |
| Treadward | hebirobotics.com/news/hebi-on-the-nfl-draft-stage |
| Inchworm | hebirobotics.com/news/hebirbr502025 |
| T-, R-, and H-Series actuators | hebirobotics.com/news/hebi-robotics-awarded-new-nasa-sbir-phase-i-contract |
| Screenshots of the monitor app in the chat | cropped from docs.hebi.us |

The renders of Tready, Maggie, Rosie, and Daisy are PNGs on a transparent background. The photos of Treadward and Inchworm are JPEGs.

The `-small` files have the pixel size at which the sampler draws them. The avatars are 192 x 192 px, and the renders of Tready, Rosie, and Daisy are 504 px high.

## Gallery photos (`apps/gallery/photos/`)

These are photos from the public HEBI press kit, https://www.hebirobotics.com/s/HEBI-Press-Photos.zip, without the ones that show people. `Albums.java` lists the pictures and their captions.

Each `name.jpg` is at most 1200 px on the long side. Pictures are never scaled up, so the small product shots keep their size. The grid shows a `name-thumb.jpg` with 256 px on the short side. Transparent PNGs are flattened onto black.

The pictures were made with ffmpeg from the original `in.png` (or `.jpg`):

    ffmpeg -i in.png -f lavfi -i color=black -filter_complex "[1:v][0:v]scale2ref[bg][fg];[bg][fg]overlay=shortest=1,format=yuvj420p,scale='if(gt(iw,ih),min(1200,iw),-2)':'if(gt(iw,ih),-2,min(1200,ih))'" -frames:v 1 -q:v 4 name.jpg
    ffmpeg -i name.jpg -vf "scale='if(lt(iw,ih),256,-2)':'if(lt(iw,ih),-2,256)'" -frames:v 1 -q:v 4 name-thumb.jpg

## Video clip (`apps/video/`)

`clip.mp4` is the clip of the video page. It is an animation from hebirobotics.com in which actuators become an arm on a tracked robot. `clip-thumb.jpg` is the poster frame.

## 3D viewer model (`apps/viewer3d/`)

`t8-actuator.mesh` is the low-poly HEBI model of the T8 actuator (A-2475). It was converted from an `.obj` and `.mtl` with `convert.py`, which also describes the file layout. The following command in `apps/viewer3d/` creates it again:

```
python convert.py A-2475_T8_Actuator.obj t8-actuator.mesh
```

## Map previews (`previews/`)

`maps-light.png` and `maps-dark.png` are the previews of the map page. They were generated with Gemini for HEBI Robotics.

## Shop products (`apps/shop/products/`)

These are the product pictures of the Shop demo. They come from the HEBI Robotics shop at https://shophebi.com and were fetched on 19 Nov 2026. Each one is the first or an isometric picture of the product.

The pictures were scaled to 600 px on the long side with Lanczos. The gripper, the tube, and the R25/R8 arm are smaller in the shop, so they kept their size. All pictures are palette PNGs with alpha, so the cards can follow the theme.

The shop shows the gripper, the H-Series, the I/O board, and the tube on white, so they were cut out in these steps:

1. A flood fill from the image border removed the white. It also removed larger white areas enclosed by the part, such as the finger openings of the gripper. The H-Series was only filled from the border, so the light metal and the white ring stay.
2. Each edge pixel was solved as a mix of the nearby part color and white, and the white was removed from it. This leaves no white fringe.

The colors were reduced twice, once before scaling to 600 px and once after it. The opaque colors were reduced by median cut with Floyd-Steinberg dithering, and the edge colors by k-means. The final palettes have 192 opaque colors and 63 edge colors. This reduced the pictures from 2.63 to 0.96 MB in total.
