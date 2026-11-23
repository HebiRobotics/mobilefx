package us.hebi.mobilefx.maps;

import javafx.application.Platform;

import java.util.Arrays;

/**
 * CameraMailbox carries a map's camera callbacks to the FX thread in order, a burst of moves as its last frame.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
final class CameraMailbox {

    /** The FX thread's consumer, as MapView's cameraChanged */
    interface Receiver {
        void cameraChanged(int type, double latitude, double longitude, double zoom, double bearing, double tilt,
                boolean gesture, long sequence, double[] corners);
    }

    CameraMailbox(Receiver receiver) {
        this.receiver = receiver;
    }

    /**
     * Queues the camera while holding this lock, its corners then by corner() and the slots by send(). A move after
     * a queued move takes its slot, and a full mailbox drops its oldest queued move, or grows when it holds none
     */
    void post(int type, double latitude, double longitude, double zoom, double bearing, double tilt,
            boolean gesture, long sequence, int count) {
        int slot = size - 1;
        if (!(type == 1 && slot >= next && types[slot] == 1)) {
            if (size == types.length) {
                makeRoom();
            }
            slot = size++;
        }
        types[slot] = type;
        values[5 * slot] = latitude;
        values[5 * slot + 1] = longitude;
        values[5 * slot + 2] = zoom;
        values[5 * slot + 3] = bearing;
        values[5 * slot + 4] = tilt;
        gestures[slot] = gesture;
        sequences[slot] = sequence;
        counts[slot] = Math.min(count, CORNERS);
        filling = slot;
    }

    /** The last posted camera's corner value, while holding this lock */
    void corner(int index, double value) {
        corners[CORNERS * filling + index] = value;
    }

    /** Delivers the posted slots inline on the FX thread, or schedules one drain */
    void send() {
        if (Platform.isFxApplicationThread()) {
            drain();
            return;
        }
        synchronized (this) {
            if (pending) {
                return;
            }
            pending = true;
        }
        Platform.runLater(drainer);
    }

    private void drain() {
        while (true) {
            int type, count;
            double latitude, longitude, zoom, bearing, tilt;
            boolean gesture;
            long sequence;
            synchronized (this) {
                if (next == size) {
                    next = size = 0;
                    pending = false;
                    return;
                }
                int slot = next++;
                type = types[slot];
                latitude = values[5 * slot];
                longitude = values[5 * slot + 1];
                zoom = values[5 * slot + 2];
                bearing = values[5 * slot + 3];
                tilt = values[5 * slot + 4];
                gesture = gestures[slot];
                sequence = sequences[slot];
                count = counts[slot];
                System.arraycopy(corners, CORNERS * slot, delivered, 0, count);
            }
            try {
                receiver.cameraChanged(type, latitude, longitude, zoom, bearing, tilt, gesture, sequence,
                        count == 0 ? null : delivered);
            } catch (Throwable e) {
                Thread thread = Thread.currentThread();
                thread.getUncaughtExceptionHandler().uncaughtException(thread, e);
            }
        }
    }

    // drops the delivered slots, else the oldest queued move, else grows
    private void makeRoom() {
        if (next > 0) {
            shift(next, 0);
            return;
        }
        int move = 0;
        while (move < size && types[move] != 1) {
            move++;
        }
        if (move == size) {
            grow();
        } else {
            shift(move + 1, move);
        }
    }

    private void shift(int from, int to) {
        int moved = size - from;
        System.arraycopy(types, from, types, to, moved);
        System.arraycopy(values, 5 * from, values, 5 * to, 5 * moved);
        System.arraycopy(gestures, from, gestures, to, moved);
        System.arraycopy(sequences, from, sequences, to, moved);
        System.arraycopy(counts, from, counts, to, moved);
        System.arraycopy(corners, CORNERS * from, corners, CORNERS * to, CORNERS * moved);
        size = to + moved;
        next = 0;
    }

    private void grow() {
        int capacity = 2 * types.length;
        types = Arrays.copyOf(types, capacity);
        values = Arrays.copyOf(values, 5 * capacity);
        gestures = Arrays.copyOf(gestures, capacity);
        sequences = Arrays.copyOf(sequences, capacity);
        counts = Arrays.copyOf(counts, capacity);
        corners = Arrays.copyOf(corners, CORNERS * capacity);
    }

    private static final int CORNERS = 16;
    private final Receiver receiver;
    private final Runnable drainer = this::drain;
    private final double[] delivered = new double[CORNERS]; // on the FX thread, passed to the receiver
    private boolean pending; // a drain scheduled
    private int next, size; // the slots [next, size) queued
    private int filling; // the last posted slot
    private int[] types = new int[8];
    private double[] values = new double[5 * 8];
    private boolean[] gestures = new boolean[8];
    private long[] sequences = new long[8];
    private int[] counts = new int[8];
    private double[] corners = new double[CORNERS * 8];

}
