package us.hebi.mobile.incubator.bluetooth;

import us.hebi.mobile.incubator.bluetooth.MobileBluetooth.ScanListener;
import us.hebi.mobile.platform.MobileServiceException;

import java.util.Objects;
import java.util.concurrent.Executor;

/**
 * A scan started by MobileBluetooth.scan. All open sessions share one scan of the system, which stops when the last
 * session is closed.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class ScanSession implements AutoCloseable {

    public ScanFilter getFilter() {
        return filter;
    }

    /**
     * @return false once the session was closed or the scan failed
     */
    public boolean isOpen() {
        return open;
    }

    /**
     * Ends the session. The listener is not called again, except for a call that the executor is already running.
     * Closing a session twice or after a failure does nothing.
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

    // Reports the failure once, which also ends the session
    void fail(MobileServiceException failure) {
        if (open) {
            open = false;
            execute(() -> listener.onScanFailed(failure));
        }
    }

    // Logs exceptions like Listeners.deliver, because the calling threads have no Java frame below that would catch
    // them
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
