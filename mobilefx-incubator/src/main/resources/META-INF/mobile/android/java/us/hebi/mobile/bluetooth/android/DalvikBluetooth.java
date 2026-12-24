package us.hebi.mobile.bluetooth.android;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.ParcelUuid;
import android.util.Log;
import android.util.SparseArray;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Android API calls of MobileBluetooth, called by the image through JNI (mobile_bluetooth.c). This class runs the
 * scan with BluetoothLeScanner and gets the state of the adapter from a broadcast, which also ends the connections of
 * DalvikBleConnection.
 * <p>
 * The calls of the image return immediately and continue on the Bluetooth thread. The broadcast and the results of the
 * scan are handled there as well, so the state below belongs to this thread.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class DalvikBluetooth {

    static boolean isAvailable(Context context) {
        return getAdapter(context) != null;
    }

    // The ordinal of MobileBluetooth.AdapterState, from any thread. Android does not need the permission for this
    static int getAdapterState(Context context) {
        BluetoothAdapter adapter = getAdapter(context);
        if (adapter == null) {
            return UNSUPPORTED;
        }
        return adapter.getState() == BluetoothAdapter.STATE_ON ? ON : OFF;
    }

    static int getSdkVersion() {
        return Build.VERSION.SDK_INT;
    }

    // Reports the current state as soon as the receiver is registered
    static void watch(Context context) {
        handler.post(() -> {
            watching = true;
            registerReceiverIfNeeded(context);
            nativeState(getAdapterState(context));
        });
    }

    static void unwatch(Context context) {
        handler.post(() -> {
            watching = false;
            unregisterReceiverIfUnused(context);
        });
    }

    // Takes the service UUIDs separated by commas, or "" for all. Restarts a running scan
    static void startScan(Context context, String services) {
        handler.post(() -> {
            stopScan(context, false);
            BluetoothAdapter adapter = getAdapter(context);
            if (adapter == null) {
                fail(UNSUPPORTED_SCAN, "no Bluetooth LE");
                return;
            }
            // before Android 12 a scan without the location permission does not throw, but finds nothing
            if (!hasScanPermission(context)) {
                fail(UNAUTHORIZED_SCAN, "not permitted");
                return;
            }
            // before Android 12 a scan finds nothing while the location is switched off
            if (Build.VERSION.SDK_INT < 31 && !isLocationEnabled(context)) {
                fail(LOCATION_OFF, "the location is off");
                return;
            }
            BluetoothLeScanner started = adapter.getBluetoothLeScanner();
            if (started == null) {
                fail(BLUETOOTH_OFF, "Bluetooth is off");
                return;
            }
            List<ScanFilter> filters = new ArrayList<>();
            for (String service : services.split(",")) {
                if (!service.isEmpty()) {
                    filters.add(new ScanFilter.Builder().setServiceUuid(ParcelUuid.fromString(service)).build());
                }
            }
            ScanSettings settings = new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build();
            ScanCallback scan = new Scan();
            try {
                started.startScan(filters, settings, scan);
            } catch (SecurityException e) {
                fail(UNAUTHORIZED_SCAN, e.getMessage());
                return;
            } catch (RuntimeException e) {
                fail(FAILED, e.getMessage());
                return;
            }
            scanner = started;
            callback = scan;
            registerReceiverIfNeeded(context);
        });
    }

    static void stopScan(Context context) {
        handler.post(() -> stopScan(context, true));
    }

    /* the Bluetooth thread from here on */

    private static void stopScan(Context context, boolean receiver) {
        if (scanner != null) {
            try {
                scanner.stopScan(callback);
            } catch (RuntimeException e) {
                // the adapter is off, so the scan has already stopped
            }
            scanner = null;
            callback = null;
        }
        seen.clear();
        if (receiver) {
            unregisterReceiverIfUnused(context);
        }
    }

    // Reports the end of the scan to the image, after the calls that the image posted earlier
    private static void fail(int failure, String reason) {
        Log.w(TAG, "scan failed: " + reason);
        nativeFailed(failure, reason);
    }

    // Listens for the state of the adapter while watching, scanning, or connected. Before Android 12 also for the
    // location being switched on or off
    static void registerReceiverIfNeeded(Context context) {
        if (registered) {
            return;
        }
        IntentFilter filter = new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
        if (Build.VERSION.SDK_INT < 31) {
            filter.addAction(LocationManager.MODE_CHANGED_ACTION);
        }
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, null, handler, Context.RECEIVER_NOT_EXPORTED);
        } else {
            context.registerReceiver(receiver, filter, null, handler);
        }
        registered = true;
    }

    static void unregisterReceiverIfUnused(Context context) {
        if (!registered || watching || scanner != null || DalvikBleConnection.hasConnections()) {
            return;
        }
        context.unregisterReceiver(receiver);
        registered = false;
    }

    private static BluetoothAdapter getAdapter(Context context) {
        if (!context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) {
            return null;
        }
        BluetoothManager manager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        return manager == null ? null : manager.getAdapter();
    }

    // Same as MobileBluetooth.checkPermission
    private static boolean hasScanPermission(Context context) {
        if (Build.VERSION.SDK_INT >= 31) {
            return isGranted(context, Manifest.permission.BLUETOOTH_SCAN) && isGranted(context, Manifest.permission.BLUETOOTH_CONNECT);
        }
        return isGranted(context, Manifest.permission.ACCESS_FINE_LOCATION);
    }

    private static boolean isGranted(Context context, String permission) {
        return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private static boolean isLocationEnabled(Context context) {
        LocationManager manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        return manager != null && manager.isLocationEnabled();
    }

    // Reports at most one result per device in MIN_GAP_NS, based on the time of the result
    private static void reportResult(ScanResult result) {
        String id = result.getDevice().getAddress();
        long nanos = result.getTimestampNanos();
        Long before = seen.get(id);
        if (result.getRssi() == 127 || before != null && nanos - before < MIN_GAP_NS) { // 127: not available
            return;
        }
        // nearby devices change their address every few minutes, so an open scan keeps finding new ones
        if (seen.size() >= MAX_SEEN) {
            seen.values().removeIf(time -> nanos - time >= MIN_GAP_NS);
        }
        seen.put(id, nanos);
        ScanRecord record = result.getScanRecord();
        String name = record != null ? record.getDeviceName() : null;
        if (name == null) {
            try {
                name = result.getDevice().getName();
            } catch (SecurityException e) {
                // no BLUETOOTH_CONNECT
            }
        }
        StringBuilder services = new StringBuilder();
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        if (record != null) {
            List<ParcelUuid> uuids = record.getServiceUuids();
            if (uuids != null) {
                for (ParcelUuid uuid : uuids) {
                    services.append(services.length() == 0 ? "" : ",").append(uuid);
                }
            }
            SparseArray<byte[]> manufacturers = record.getManufacturerSpecificData();
            for (int i = 0; manufacturers != null && i < manufacturers.size(); i++) {
                int company = manufacturers.keyAt(i);
                byte[] bytes = manufacturers.valueAt(i);
                int length = bytes == null ? 0 : Math.min(bytes.length, 0xFFFF);
                data.write(company);
                data.write(company >> 8);
                data.write(length);
                data.write(length >> 8);
                data.write(bytes == null ? new byte[0] : bytes, 0, length);
            }
        }
        nativeResult(id, name, result.getRssi(), services.toString(), data.toByteArray(), nanos);
    }

    // The Bluetooth thread, shared by both classes. It starts on first use and never quits
    static final Handler handler = startThread();

    private static Handler startThread() {
        HandlerThread thread = new HandlerThread("mobile-bluetooth");
        thread.start();
        return new Handler(thread.getLooper());
    }

    // BluetoothLeScanner calls back on the main thread. Each call is posted to the Bluetooth thread and ignored once
    // its scan has stopped
    private static final class Scan extends ScanCallback {

        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            handler.post(() -> {
                if (this == callback) {
                    reportResult(result);
                }
            });
        }

        @Override
        public void onBatchScanResults(List<ScanResult> results) {
            for (ScanResult result : results) {
                onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, result);
            }
        }

        // Android does not report SCAN_FAILED_SCANNING_TOO_FREQUENTLY. If scans start too often, there are just no
        // results
        @Override
        public void onScanFailed(int errorCode) {
            handler.post(() -> {
                if (this == callback) {
                    scanner = null;
                    callback = null;
                    seen.clear();
                    fail(FAILED, "BluetoothLeScanner error " + errorCode);
                }
            });
        }

    }

    // Runs on the Bluetooth thread. A scan ends when the adapter turns off, and before Android 12 also when the
    // location is switched off. The connections already end while the adapter is turning off
    private static final BroadcastReceiver receiver = new BroadcastReceiver() {

        @Override
        public void onReceive(Context context, Intent intent) {
            if (LocationManager.MODE_CHANGED_ACTION.equals(intent.getAction())) {
                if (scanner != null && !isLocationEnabled(context)) {
                    stopScan(context, false);
                    fail(LOCATION_OFF, "the location was switched off");
                }
                return;
            }
            int state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR);
            if (state == BluetoothAdapter.STATE_TURNING_OFF || state == BluetoothAdapter.STATE_OFF) {
                DalvikBleConnection.endAllConnections();
            }
            nativeState(getAdapterState(context));
        }

    };

    // Call MobileBluetooth.onAdapterState, onScanResult and onScanFailed in the image (mobile_bluetooth.c)
    private static native void nativeState(int state);

    private static native void nativeResult(String id, String name, int rssi, String services, byte[] data, long nanos);

    private static native void nativeFailed(int failure, String reason);

    private DalvikBluetooth() {
    }

    private static boolean watching; // a listener for the adapter state is set
    private static boolean registered; // the receiver
    private static BluetoothLeScanner scanner; // of the running scan, or null
    private static ScanCallback callback; // of the running scan, or null
    private static final Map<String, Long> seen = new HashMap<>(); // address to last result time, see reportResult

    private static final String TAG = "mobile-bluetooth";
    private static final long MIN_GAP_NS = 100_000_000L;
    private static final int MAX_SEEN = 512;

    // MobileBluetooth.AdapterState
    private static final int UNSUPPORTED = 0, OFF = 2, ON = 3;

    // The codes of MobileBluetooth for a failed scan
    private static final int UNSUPPORTED_SCAN = 0, UNAUTHORIZED_SCAN = 1, BLUETOOTH_OFF = 2, LOCATION_OFF = 3, FAILED = 4;

}
