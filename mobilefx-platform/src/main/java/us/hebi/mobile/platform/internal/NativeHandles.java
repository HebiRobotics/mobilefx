package us.hebi.mobile.platform.internal;

import org.graalvm.nativeimage.ImageInfo;
import org.graalvm.nativeimage.ObjectHandle;
import org.graalvm.nativeimage.ObjectHandles;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Strong handles from native wrappers to their Java objects, with one instance per kind of wrapper. Can be used from
 * any thread.
 * <p>
 * The native object gets the handle when it is created and passes the handle back in every upcall. Closing the native
 * object ends with an unregister upcall that destroys the handle, so no callback sees a freed slot. Objects that are
 * not closed stay alive.
 *
 * @author Florian Enner
 * @since 21 Nov 2026
 */
public final class NativeHandles<T> {

    /** @param kind the name in the open counts, such as "web view" */
    public NativeHandles(String kind) {
        this.kind = kind;
        ALL.add(this);
    }

    /** @return a new handle to the object, null outside an image */
    public ObjectHandle create(T object) {
        if (!ImageInfo.inImageRuntimeCode()) {
            return null;
        }
        ObjectHandle handle = getOrCreateHandles().create(object);
        open.incrementAndGet();
        return handle;
    }

    /** @return the object of a live handle */
    public T get(ObjectHandle handle) {
        return getOrCreateHandles().get(handle);
    }

    /**
     * Frees the handle. Called for the unregister upcall of a native close, or after a create that made no native
     * object. Does nothing outside an image.
     */
    public void destroy(ObjectHandle handle) {
        if (!ImageInfo.inImageRuntimeCode()) {
            return;
        }
        getOrCreateHandles().destroy(handle);
        open.decrementAndGet();
    }

    /** Increments the open count for a kind without upcalls, such as a plain native view */
    public void incrementOpenCount() {
        open.incrementAndGet();
    }

    /** Decrements the open count for a kind without upcalls */
    public void decrementOpenCount() {
        open.decrementAndGet();
    }

    /** @return the number of open objects */
    public int getOpenCount() {
        return open.get();
    }

    /** @return the open count of every kind, in the order in which the kinds were created */
    public static Map<String, Integer> getOpenCounts() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (NativeHandles<?> handles : ALL) {
            counts.merge(handles.kind, handles.getOpenCount(), Integer::sum);
        }
        return counts;
    }

    private ObjectHandles getOrCreateHandles() {
        ObjectHandles value = handles;
        if (value == null) {
            synchronized (this) {
                if (handles == null) {
                    handles = ObjectHandles.create();
                }
                value = handles;
            }
        }
        return value;
    }

    private final String kind;
    private final AtomicInteger open = new AtomicInteger();
    // made on the first create, since ObjectHandles.create throws on HotSpot
    private volatile ObjectHandles handles;
    private static final List<NativeHandles<?>> ALL = new CopyOnWriteArrayList<>();

}
