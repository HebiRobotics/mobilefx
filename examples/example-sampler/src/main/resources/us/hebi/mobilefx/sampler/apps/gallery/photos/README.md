# Gallery photos

These are photos from HEBI's public press kit, https://www.hebirobotics.com/s/HEBI-Press-Photos.zip, with the people
left out. Each `name.jpg` is at most 1200 px on the long side and never scaled up, so the small product shots keep
their size. Each has a `name-thumb.jpg` with 256 px on the short side for the grid. Transparent PNGs are flattened
onto black. Each picture was made with ffmpeg from the original `in.png` (or `.jpg`):

    ffmpeg -i in.png -f lavfi -i color=black -filter_complex "[1:v][0:v]scale2ref[bg][fg];[bg][fg]overlay=shortest=1,format=yuvj420p,scale='if(gt(iw,ih),min(1200,iw),-2)':'if(gt(iw,ih),-2,min(1200,ih))'" -frames:v 1 -q:v 4 name.jpg
    ffmpeg -i name.jpg -vf "scale='if(lt(iw,ih),256,-2)':'if(lt(iw,ih),-2,256)'" -frames:v 1 -q:v 4 name-thumb.jpg

`Albums.java` lists the pictures and their captions.

These files are copyright HEBI Robotics and not under the Apache License of this repository. They are here for the sampler only, as the License section of the repository's README says.
