package us.hebi.mobile.incubator.audio;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * A RIFF WAVE file of 16-bit PCM. Its two sizes are written again about every second of sound, so the file of
 * a killed app keeps all but its last second
 *
 * @author Florian Enner
 * @since 3 Dec 2026
 */
final class WavSink implements AudioSink {

    WavSink(Path file, AudioFormat format) throws IOException {
        int frameBytes = format.getChannels() * Short.BYTES;
        secondBytes = (long) format.getSampleRate() * frameBytes;
        nextSizes = secondBytes;
        channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
        try {
            ByteBuffer header = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN);
            header.put(toAscii("RIFF")).putInt(HEADER_BYTES - 8).put(toAscii("WAVE"));
            header.put(toAscii("fmt ")).putInt(16).putShort((short) 1).putShort((short) format.getChannels())
                    .putInt(format.getSampleRate()).putInt((int) secondBytes).putShort((short) frameBytes).putShort((short) 16);
            header.put(toAscii("data")).putInt(0);
            writeFully(header.flip());
        } catch (IOException e) {
            channel.close();
            throw e;
        }
    }

    @Override
    public void write(ShortBuffer frames) throws IOException {
        int length = frames.remaining() * Short.BYTES;
        if (bytes.capacity() < length) {
            bytes = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN);
        }
        bytes.clear();
        bytes.asShortBuffer().put(frames);
        writeFully(bytes.limit(length));
        dataBytes += length;
        if (dataBytes >= nextSizes) {
            writeSizes();
            nextSizes = dataBytes + secondBytes;
        }
    }

    @Override
    public void finish() throws IOException {
        try {
            writeSizes();
        } finally {
            channel.close();
        }
    }

    // The RIFF chunk's size after its first 8 bytes and the data chunk's, which wrap beyond 4 GB
    private void writeSizes() throws IOException {
        ByteBuffer size = ByteBuffer.allocate(Integer.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        channel.write(size.putInt(0, (int) (HEADER_BYTES - 8 + dataBytes)).rewind(), 4);
        channel.write(size.putInt(0, (int) dataBytes).rewind(), HEADER_BYTES - 4);
    }

    private void writeFully(ByteBuffer buffer) throws IOException {
        while (buffer.hasRemaining()) {
            channel.write(buffer);
        }
    }

    private static byte[] toAscii(String id) {
        return id.getBytes(StandardCharsets.US_ASCII);
    }

    private static final int HEADER_BYTES = 44;
    private final FileChannel channel;
    private final long secondBytes;
    private ByteBuffer bytes = ByteBuffer.allocate(0);
    private long dataBytes;
    private long nextSizes;

}
