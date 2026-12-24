package us.hebi.mobile.incubator.audio;

import java.util.Objects;

/**
 * The format of captured sound: signed 16-bit PCM with one or two channels. The samples of the channels are
 * interleaved, and they use the byte order of the platform.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class AudioFormat {

    /** What the system does to the sound before the app gets it */
    public enum Processing {
        /**
         * No processing. This is the measurement mode on iOS, and the UNPROCESSED input on Android, or
         * VOICE_RECOGNITION on a phone without that input.
         */
        RAW,
        /**
         * Echo cancellation, noise suppression, and gain control for calls. This is the voice processing in the voice
         * chat mode on iOS, and the VOICE_COMMUNICATION input on Android.
         */
        VOICE
    }

    /**
     * Creates a format for RAW sound
     *
     * @param sampleRate [Hz] frames per second
     * @param channels   1 for mono, 2 for stereo
     */
    public AudioFormat(int sampleRate, int channels) {
        this(sampleRate, channels, Processing.RAW);
    }

    /**
     * @param sampleRate [Hz] frames per second
     * @param channels   1 for mono, 2 for stereo
     * @param processing ignored on the desktop, where the processing depends on the settings of the system
     */
    public AudioFormat(int sampleRate, int channels, Processing processing) {
        if (sampleRate <= 0) {
            throw new IllegalArgumentException("sample rate " + sampleRate + " Hz");
        }
        if (channels != 1 && channels != 2) {
            throw new IllegalArgumentException(channels + " channels, 1 or 2");
        }
        this.sampleRate = sampleRate;
        this.channels = channels;
        this.processing = Objects.requireNonNull(processing, "processing");
    }

    /**
     * @return [Hz] frames per second
     */
    public int getSampleRate() {
        return sampleRate;
    }

    public int getChannels() {
        return channels;
    }

    public Processing getProcessing() {
        return processing;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof AudioFormat other && sampleRate == other.sampleRate && channels == other.channels
                && processing == other.processing;
    }

    @Override
    public int hashCode() {
        return Objects.hash(sampleRate, channels, processing);
    }

    @Override
    public String toString() {
        return sampleRate + " Hz, " + (channels == 1 ? "mono" : "stereo") + ", 16-bit PCM, " + processing;
    }

    private final int sampleRate;
    private final int channels;
    private final Processing processing;

}
