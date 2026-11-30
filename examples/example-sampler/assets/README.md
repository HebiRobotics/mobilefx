# example-sampler-assets

HEBI's files that the sampler shows: the pictures of its robots and actuators, the photos of the Gallery, the video clip, the T8 actuator model, the map previews and the Shop's product pictures. They are in `src/main/resources/us/hebi/mobilefx/sampler`, at the paths the sampler's classes load them from. This module is the sampler's only part that is not under the Apache License: the files are copyright HEBI Robotics and under their own [LICENSE](LICENSE), which lets anyone build and run the sampler with them. The module is never published.

## Robots and actuators (`photos/`)

HEBI's own robot and actuator pictures, scaled down for the sampler. Tready, Maggie and Rosie are from docs.hebi.us/hardware.html, Daisy from hebirobotics.com/robot-kits, Treadward from hebirobotics.com/news/hebi-on-the-nfl-draft-stage, Inchworm from hebirobotics.com/news/hebirbr502025, and the T-, R- and H-Series actuators from hebirobotics.com/news/hebi-robotics-awarded-new-nasa-sbir-phase-i-contract. The renders of Tready, Maggie, Rosie and Daisy are PNGs on a transparent background, the photos of Treadward and Inchworm JPEGs. The chat's screenshots of the monitor app are cropped from docs.hebi.us.

The -small files are downsized copies at the device pixels the sampler draws them at: the avatars at 192 x 192 px, the renders of Tready, Rosie and Daisy 504 px high.

## Gallery photos (`apps/gallery/photos/`)

These are photos from HEBI's public press kit, https://www.hebirobotics.com/s/HEBI-Press-Photos.zip, with the people
left out. Each `name.jpg` is at most 1200 px on the long side and never scaled up, so the small product shots keep
their size. Each has a `name-thumb.jpg` with 256 px on the short side for the grid. Transparent PNGs are flattened
onto black. Each picture was made with ffmpeg from the original `in.png` (or `.jpg`):

    ffmpeg -i in.png -f lavfi -i color=black -filter_complex "[1:v][0:v]scale2ref[bg][fg];[bg][fg]overlay=shortest=1,format=yuvj420p,scale='if(gt(iw,ih),min(1200,iw),-2)':'if(gt(iw,ih),-2,min(1200,ih))'" -frames:v 1 -q:v 4 name.jpg
    ffmpeg -i name.jpg -vf "scale='if(lt(iw,ih),256,-2)':'if(lt(iw,ih),-2,256)'" -frames:v 1 -q:v 4 name-thumb.jpg

`Albums.java` lists the pictures and their captions.

## Video clip (`apps/video/`)

`clip.mp4` is a clip from a HEBI field test at the Allegheny River for the video page, and `clip-thumb.jpg` its poster frame.

## 3D viewer model (`apps/viewer3d/`)

`t8-actuator.mesh` is HEBI's low-poly model of the T8 actuator (A-2475), converted from its `.obj` and `.mtl` with
`convert.py`, which also describes the layout. To make it again, from `apps/viewer3d/`:

```
python convert.py A-2475_T8_Actuator.obj t8-actuator.mesh
```

## Map previews (`previews/`)

`maps-light.png` and `maps-dark.png` are the map page's previews, generated with Gemini for HEBI Robotics.

## Shop products (`apps/shop/products/`)

Product pictures for the Shop demo, from HEBI Robotics' own shop at https://shophebi.com (the first or an
isometric product picture of each product), fetched on 19 Nov 2026 and scaled to 600 px on the long side with
Lanczos, or kept at their size where the shop's picture is smaller (gripper, tube and R25/R8 arm). All have alpha, so
the cards can follow the theme, and all are palette PNGs.

The shop has the gripper, H-Series, I/O board and tube on white. They were cut out with a flood fill of the white
from the image border (and of larger white areas enclosed by the part, such as the gripper's finger openings), a soft
edge that solves each edge pixel as a mix of the nearby part color and white, and the white un-matted out of those
edge pixels so no white fringe remains. The H-Series is keyed from the border only, so its light metal and white ring
stay. Before the scale to 600 px, the palette had the opaque colors by median cut with Floyd-Steinberg dithering, and
the edge colors by k-means.
After the scale, the scaled ones went back to a palette the same way, 192 opaque colors by median cut with
dithering and 63 edge colors by k-means (2.63 to 0.96 MB in total).
