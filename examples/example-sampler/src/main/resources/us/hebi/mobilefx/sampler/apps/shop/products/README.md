Product pictures for the Shop demo, from HEBI Robotics' own shop at https://shophebi.com (the first or an
isometric product picture of each product), fetched on 19 Nov 2026 and scaled to 960 px on the long side, or kept
at their size where the shop's picture is smaller (gripper, H-Series, I/O board, tube, H25 arm link and R25/R8 arm).
All are palette PNGs with alpha, so the cards can follow the theme.

The shop has the gripper, H-Series, I/O board and tube on white. They were cut out with a flood fill of the white
from the image border (and of larger white areas enclosed by the part, such as the gripper's finger openings), a soft
edge that solves each edge pixel as a mix of the nearby part color and white, and the white un-matted out of those
edge pixels so no white fringe remains. The H-Series is keyed from the border only, so its light metal and white ring
stay. The palette has the opaque colors by median cut with Floyd-Steinberg dithering, and the edge colors by k-means.
