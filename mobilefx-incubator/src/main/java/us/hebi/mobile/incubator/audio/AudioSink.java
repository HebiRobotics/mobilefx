package us.hebi.mobile.incubator.audio;

import java.io.IOException;
import java.nio.ShortBuffer;

/**
 * The file that the thread of a recording writes the frames into. It is opened on the thread that called record.
 *
 * @author Florian Enner
 * @since 3 Dec 2026
 */
interface AudioSink {

    /**
     * Writes the frames between the position and the limit of the buffer, and moves the position past them
     */
    void write(ShortBuffer frames) throws IOException;

    /**
     * Completes the file and closes it, also after a failed write
     */
    void finish() throws IOException;

}
