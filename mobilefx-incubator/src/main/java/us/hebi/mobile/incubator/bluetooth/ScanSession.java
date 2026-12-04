package us.hebi.mobile.incubator.bluetooth;

import us.hebi.mobile.incubator.bluetooth.MobileBluetooth.ScanListener;
import us.hebi.mobile.platform.MobileServiceException;

import java.util.Objects;
import java.util.concurrent.Executor;

/**
 * A scan started by MobileBluetooth.scan. The system scans while any session is open, and
 * closing the last one stops it.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class ScanSession implements AutoCloseable {

    public ScanFilter getFilter() {
        return filter;
    }

    /**
     * @return false once closed or failed
     */
    public boolean isOpen() {
        return open;
    }

    /**
     * Stops reporting, also after a failure. Does nothing the second time. The listener is not
     * called again, except by a call its executor is already running
     */
    @Override
    public void close() {
        if (open) {
            open = false;
            MobileBluetooth.stop(this);
        }
    }

    ScanSession(ScanFilter filter, ScanListener listener, Executor executor) {
        this.filter = Objects.requireNonNull(filter, "filter");
        this.listener = Objects.requireNonNull(listener, "listener");
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    void deliver(ScanResult result) {
        if (open && filter.matches(result)) {
            execute(() -> {
                if (open) {
                    listener.onScanResult(result);
                }
            });
        }
    }

    // Once, and the session ends with it
    void fail(MobileServiceException failure) {
        if (open) {
            open = false;
            execute(() -> listener.onScanFailed(failure));
        }
    }

    // As in Listeners.deliver, whose threads have no Java frame below to catch what a listener throws
    private void execute(Runnable call) {
        try {
            executor.execute(call);
        } catch (Throwable t) {
            System.getLogger("mobile-platform").log(System.Logger.Level.ERROR, "a scan listener threw", t);
        }
    }

    private final ScanFilter filter;
    private final ScanListener listener;
    private final Executor executor;
    private volatile boolean open = true;

}
