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
