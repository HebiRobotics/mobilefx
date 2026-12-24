package us.hebi.mobilefx.maps;

import javafx.application.Platform;
import us.hebi.mobilefx.host.internal.FxThread;

import java.util.Arrays;

/**
 * Passes the camera callbacks of a map to the FX thread in order. Several moves in a row are combined into the last
 * one.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
final class CameraEventQueue {

    /** Receives the events on the FX thread, see handleCameraChanged in MapView */
    interface Receiver {
        void onCameraChanged(int type, double latitude, double longitude, double zoom, double bearing, double tilt,
                boolean gesture, long sequence, double[] corners);
    }

    CameraEventQueue(Receiver receiver) {
        this.receiver = receiver;
        createSlots(0);
    }

    /**
     * Queues a camera event. The caller has to hold the lock of this object while it calls this method and then
     * corner() for each value of the corners. After that it calls send() without the lock. A move directly after a
     * queued move replaces it. A full queue drops the oldest queued move, or grows if it contains no moves.
     */
    void post(int type, double latitude, double longitude, double zoom, double bearing, double tilt,
            boolean gesture, long sequence, int count) {
        int index = size - 1;
        if (!(type == 1 && index >= next && slots[index].type == 1)) {
            if (size == slots.length) {
                makeRoom();
            }
            index = size++;
        }
        Slot slot = filling = slots[index];
        slot.type = type;
        slot.latitude = latitude;
        slot.longitude = longitude;
        slot.zoom = zoom;
        slot.bearing = bearing;
        slot.tilt = tilt;
        slot.gesture = gesture;
        slot.sequence = sequence;
        slot.count = Math.min(count, CORNERS);
    }

    /** Sets a corner value of the last posted event. The caller has to hold the lock of this object. */
    void setCorner(int index, double value) {
        filling.corners[index] = value;
    }

    /** Delivers the queued events immediately on the FX thread. Any other thread schedules a single delivery. */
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
        Slot out = delivered;
        while (true) {
            synchronized (this) {
                if (next == size) {
                    next = size = 0;
                    pending = false;
                    return;
                }
                out.copyFrom(slots[next++]);
            }
            try {
                receiver.onCameraChanged(out.type, out.latitude, out.longitude, out.zoom, out.bearing, out.tilt,
                        out.gesture, out.sequence, out.count == 0 ? null : out.corners);
            } catch (Throwable e) {
                FxThread.reportUncaught(e);
            }
        }
    }

    // drops the delivered slots, otherwise the oldest queued move, otherwise grows
    private void makeRoom() {
        if (next > 0) {
            shift(next, 0);
            return;
        }
        int move = 0;
        while (move < size && slots[move].type != 1) {
            move++;
        }
        if (move == size) {
            int capacity = slots.length;
            slots = Arrays.copyOf(slots, 2 * capacity);
            createSlots(capacity);
        } else {
            shift(move + 1, move);
        }
    }

    // moves the slots [from, size) to [to, ...) and rotates the dropped slots behind them for reuse
    private void shift(int from, int to) {
        reverse(to, from);
        reverse(from, size);
        reverse(to, size);
        size -= from - to;
        next = 0;
    }

    private void reverse(int from, int to) {
        for (int i = from, j = to - 1; i < j; i++, j--) {
            Slot slot = slots[i];
            slots[i] = slots[j];
            slots[j] = slot;
        }
    }

    private void createSlots(int from) {
        for (int i = from; i < slots.length; i++) {
            slots[i] = new Slot();
        }
    }

    private static final class Slot {

        void copyFrom(Slot slot) {
            type = slot.type;
            latitude = slot.latitude;
            longitude = slot.longitude;
            zoom = slot.zoom;
            bearing = slot.bearing;
            tilt = slot.tilt;
            gesture = slot.gesture;
            sequence = slot.sequence;
            count = slot.count;
            System.arraycopy(slot.corners, 0, corners, 0, count);
        }

        int type, count;
        double latitude, longitude, zoom, bearing, tilt;
        boolean gesture;
        long sequence;
        final double[] corners = new double[CORNERS];

    }

    private static final int CORNERS = 16;
    private final Receiver receiver;
    private final Runnable drainer = this::drain;
    private final Slot delivered = new Slot(); // on the FX thread, the receiver gets its corners
    private boolean pending; // whether a delivery is scheduled
    private int next, size; // the slots [next, size) are queued
    private Slot filling; // the last posted slot
    private Slot[] slots = new Slot[8];

}
