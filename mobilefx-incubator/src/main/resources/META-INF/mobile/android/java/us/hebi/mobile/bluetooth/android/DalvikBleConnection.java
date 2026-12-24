package us.hebi.mobile.bluetooth.android;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothStatusCodes;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.util.SparseIntArray;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Android API calls of BleConnection, called by the image through JNI (mobile_bluetooth.c).
 * <p>
 * Each connection has one BluetoothGatt, which runs one operation at a time. The requests therefore wait in a queue,
 * and each one completes from the callback of the operation. The calls of the image return immediately and continue on
 * the Bluetooth thread (DalvikBluetooth.handler), which also gets the GATT callbacks. The state below belongs to this
 * thread, except for the map of connections and the MTU.
 * <p>
 * A new connection asks for the largest MTU before it reports itself as connected. If the device does not answer within
 * MTU_WAIT_MS, it reports itself with the default MTU, but operations still wait for the answer. The connection ends if
 * the MTU request gets no answer within MTU_ANSWER_MS, or an operation gets none within ANSWER_WAIT_MS.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class DalvikBleConnection {

    static void connect(Context context, int connection, String address) {
        DalvikBluetooth.handler.post(() -> {
            BluetoothManager manager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = manager == null
                    || !context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
                    ? null : manager.getAdapter();
            if (adapter == null) {
                nativeConnection(connection, UNSUPPORTED, "no Bluetooth LE");
                return;
            }
            // before Android 12 the legacy BLUETOOTH permission is granted with the install
            if (Build.VERSION.SDK_INT >= 31 && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED) {
                nativeConnection(connection, UNAUTHORIZED, "not permitted");
                return;
            }
            if (!adapter.isEnabled()) {
                nativeConnection(connection, BLUETOOTH_OFF, "Bluetooth is off");
                return;
            }
            if (!BluetoothAdapter.checkBluetoothAddress(address)) {
                nativeConnection(connection, FAILED, "not a Bluetooth address: " + address);
                return;
            }
            DalvikBleConnection opened = new DalvikBleConnection(connection, context, adapter);
            try {
                opened.gatt = adapter.getRemoteDevice(address).connectGatt(context, false, opened.callback,
                        BluetoothDevice.TRANSPORT_LE, BluetoothDevice.PHY_LE_1M_MASK, DalvikBluetooth.handler);
            } catch (SecurityException e) {
                nativeConnection(connection, UNAUTHORIZED, e.getMessage());
                return;
            }
            if (opened.gatt == null) {
                nativeConnection(connection, FAILED, "no GATT client");
                return;
            }
            connections.put(connection, opened);
            DalvikBluetooth.registerReceiverIfNeeded(context);
        });
    }

    // Does not report anything, since the image already forgot the connection
    static void disconnect(int connection) {
        DalvikBluetooth.handler.post(() -> {
            DalvikBleConnection closed = connections.remove(connection);
            if (closed != null) {
                closed.release();
            }
        });
    }

    static void discover(int connection, long request) {
        queue(connection, new Operation(request, DISCOVER, null, null));
    }

    static void read(int connection, long request, String service, String characteristic) {
        queue(connection, new Operation(request, READ, service, characteristic));
    }

    static void write(int connection, long request, String service, String characteristic, byte[] value,
                      boolean withResponse) {
        Operation write = new Operation(request, withResponse ? WRITE : WRITE_WITHOUT_RESPONSE, service, characteristic);
        write.value = value;
        queue(connection, write);
    }

    // The packets of the notifications are marked with the packetId
    static void subscribe(int connection, long request, String service, String characteristic, int packetId,
                          boolean on) {
        Operation subscribe = new Operation(request, SUBSCRIBE, service, characteristic);
        subscribe.packetId = packetId;
        subscribe.on = on;
        queue(connection, subscribe);
    }

    // From any thread. With response the limit is 512, and Android splits the value into a long write. Without response
    // it depends on the MTU, but an attribute never holds more than 512 bytes
    static int getMaxWriteLength(int connection, boolean withResponse) {
        DalvikBleConnection open = connections.get(connection);
        return open == null ? 0 : withResponse ? MAX_VALUE : Math.min(MAX_VALUE, open.mtu - ATT_HEADER);
    }

    // Called by the receiver of DalvikBluetooth, since Android drops its clients without a callback when the adapter
    // turns off
    static void endAllConnections() {
        for (DalvikBleConnection open : new ArrayList<>(connections.values())) {
            open.reportEnd("Bluetooth was switched off");
        }
    }

    static boolean hasConnections() {
        return !connections.isEmpty();
    }

    private static void queue(int connection, Operation operation) {
        DalvikBluetooth.handler.post(() -> {
            DalvikBleConnection open = connections.get(connection);
            if (open == null || !open.connected) {
                nativeResult(connection, operation.request, FAILED, null, "not connected");
                return;
            }
            open.operations.add(operation);
            open.startNextOperation();
        });
    }

    /* the Bluetooth thread from here on */

    private DalvikBleConnection(int id, Context context, BluetoothAdapter adapter) {
        this.id = id;
        this.context = context;
        this.adapter = adapter;
    }

    // Starts the next operation if none is running and the MTU is known. Operations that can't start fail immediately
    private void startNextOperation() {
        while (running == null && !mtuAsked && !operations.isEmpty()) {
            Operation operation = operations.poll();
            String refused;
            try {
                refused = start(operation);
            } catch (RuntimeException e) {
                refused = e.toString(); // Android 13 and later throw for some invalid values
            }
            if (refused == null) {
                running = operation;
                DalvikBluetooth.handler.postDelayed(unanswered, ANSWER_WAIT_MS);
            } else {
                nativeResult(id, operation.request, FAILED, null, refused);
            }
        }
    }

    // Returns null if the operation was started, otherwise the reason why not
    @SuppressWarnings("deprecation")
    private String start(Operation operation) {
        if (operation.kind == DISCOVER) {
            return gatt.discoverServices() ? null : "discovery not started";
        }
        BluetoothGattService service = gatt.getService(UUID.fromString(operation.service));
        BluetoothGattCharacteristic characteristic = service == null ? null
                : service.getCharacteristic(UUID.fromString(operation.characteristic));
        if (characteristic == null) {
            return "no characteristic " + operation.characteristic + " in service " + operation.service
                    + (service == null ? ", none such or not discovered" : "");
        }
        switch (operation.kind) {
            case READ:
                return gatt.readCharacteristic(characteristic) ? null : "read not started";
            case WRITE:
            case WRITE_WITHOUT_RESPONSE: {
                int type = operation.kind == WRITE ? BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                        : BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE;
                if (Build.VERSION.SDK_INT >= 33) {
                    int status = gatt.writeCharacteristic(characteristic, operation.value, type);
                    return status == BluetoothStatusCodes.SUCCESS ? null : "write not started, status " + status;
                }
                characteristic.setWriteType(type);
                characteristic.setValue(operation.value);
                return gatt.writeCharacteristic(characteristic) ? null : "write not started";
            }
            default: {
                int properties = characteristic.getProperties();
                boolean notify = (properties & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0;
                if (!notify && (properties & BluetoothGattCharacteristic.PROPERTY_INDICATE) == 0) {
                    return "characteristic " + operation.characteristic + " neither notifies nor indicates";
                }
                BluetoothGattDescriptor cccd = characteristic.getDescriptor(CCCD);
                if (cccd == null) {
                    return "characteristic " + operation.characteristic + " has no CCCD";
                }
                if (!gatt.setCharacteristicNotification(characteristic, operation.on)) {
                    return "notifications not changed";
                }
                // set before the answer of the descriptor, so notifications that arrive earlier are kept
                if (operation.on) {
                    packetIds.put(characteristic.getInstanceId(), operation.packetId);
                } else {
                    packetIds.delete(characteristic.getInstanceId());
                }
                byte[] value = !operation.on ? BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
                        : notify ? BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        : BluetoothGattDescriptor.ENABLE_INDICATION_VALUE;
                if (Build.VERSION.SDK_INT >= 33) {
                    int status = gatt.writeDescriptor(cccd, value);
                    return status == BluetoothStatusCodes.SUCCESS ? null : "descriptor not written, status " + status;
                }
                cccd.setValue(value);
                return gatt.writeDescriptor(cccd) ? null : "descriptor not written";
            }
        }
    }

    // Completes the running operation if it is of this kind
    private void completeOperation(int kind, int status, byte[] value) {
        Operation operation = running;
        if (operation == null || operation.kind != kind && !(kind == WRITE && operation.kind == WRITE_WITHOUT_RESPONSE)) {
            return;
        }
        running = null;
        DalvikBluetooth.handler.removeCallbacks(unanswered);
        if (status == BluetoothGatt.GATT_SUCCESS) {
            nativeResult(id, operation.request, DONE, value, null);
        } else {
            nativeResult(id, operation.request, FAILED, null, "GATT status " + status);
        }
        startNextOperation();
    }

    // Frees the client slot, because Android does not do it on a disconnect
    private void release() {
        DalvikBluetooth.handler.removeCallbacks(mtuUnanswered);
        DalvikBluetooth.handler.removeCallbacks(mtuNeverAnswered);
        DalvikBluetooth.handler.removeCallbacks(unanswered);
        gatt.disconnect();
        gatt.close();
        operations.clear();
        running = null;
        packetIds.clear();
        DalvikBluetooth.unregisterReceiverIfUnused(context);
    }

    // Called when the device, the system, or the adapter ended the connection. Reports it to the image once
    private void reportEnd(String reason) {
        boolean was = connected;
        connections.remove(id);
        release();
        Log.i(TAG, (was ? "disconnected" : "not connected") + ", " + reason);
        if (!adapter.isEnabled()) {
            nativeConnection(id, BLUETOOTH_OFF, "Bluetooth is off");
        } else {
            nativeConnection(id, FAILED, (was ? "disconnected" : "not connected") + ", " + reason);
        }
    }

    // "service:characteristic/bits,...;..." with the bits of BleCharacteristic
    private static byte[] encodeServices(BluetoothGatt gatt) {
        StringBuilder text = new StringBuilder();
        for (BluetoothGattService service : gatt.getServices()) {
            text.append(text.length() == 0 ? "" : ";").append(service.getUuid()).append(':');
            String separator = "";
            for (BluetoothGattCharacteristic characteristic : service.getCharacteristics()) {
                int properties = characteristic.getProperties();
                int bits = ((properties & BluetoothGattCharacteristic.PROPERTY_READ) != 0 ? 1 : 0)
                        | ((properties & BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ? 2 : 0)
                        | ((properties & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0 ? 4 : 0)
                        | ((properties & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0 ? 8 : 0)
                        | ((properties & BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0 ? 16 : 0);
                text.append(separator).append(characteristic.getUuid()).append('/').append(bits);
                separator = ",";
            }
        }
        return text.toString().getBytes(StandardCharsets.UTF_8);
    }

    // Takes the time first and then writes the packet into the ring
    private void writeNotification(BluetoothGatt from, BluetoothGattCharacteristic characteristic, byte[] value) {
        long nanos = SystemClock.elapsedRealtimeNanos();
        int index = packetIds.indexOfKey(characteristic.getInstanceId());
        if (from == gatt && index >= 0 && value != null) {
            nativeNotification(id, packetIds.valueAt(index), nanos, value);
        }
    }

    // Runs on the Bluetooth thread (handler passed to connectGatt)
    private final BluetoothGattCallback callback = new BluetoothGattCallback() {

        @Override
        public void onConnectionStateChange(BluetoothGatt from, int status, int newState) {
            if (from != gatt || connections.get(id) != DalvikBleConnection.this) {
                return;
            }
            if (newState == BluetoothGatt.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                if (from.requestMtu(MTU)) {
                    mtuAsked = true;
                    DalvikBluetooth.handler.postDelayed(mtuUnanswered, MTU_WAIT_MS);
                    DalvikBluetooth.handler.postDelayed(mtuNeverAnswered, MTU_ANSWER_MS);
                } else {
                    reportConnected();
                }
                return;
            }
            if (newState != BluetoothGatt.STATE_DISCONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                return;
            }
            reportEnd("GATT status " + status);
        }

        // also called when the device asks for another MTU later
        @Override
        public void onMtuChanged(BluetoothGatt from, int negotiated, int status) {
            if (from != gatt || connections.get(id) != DalvikBleConnection.this) {
                return;
            }
            if (status == BluetoothGatt.GATT_SUCCESS) {
                mtu = negotiated;
            }
            mtuAsked = false;
            DalvikBluetooth.handler.removeCallbacks(mtuNeverAnswered);
            if (!connected) {
                DalvikBluetooth.handler.removeCallbacks(mtuUnanswered);
                reportConnected();
            }
            startNextOperation();
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt from, int status) {
            if (from == gatt) {
                completeOperation(DISCOVER, status, status == BluetoothGatt.GATT_SUCCESS ? encodeServices(from) : null);
            }
        }

        // Android 13 and later, with the value that was read
        @Override
        public void onCharacteristicRead(BluetoothGatt from, BluetoothGattCharacteristic characteristic, byte[] value,
                                         int status) {
            if (from == gatt) {
                completeOperation(READ, status, value);
            }
        }

        @Override
        @SuppressWarnings("deprecation")
        public void onCharacteristicRead(BluetoothGatt from, BluetoothGattCharacteristic characteristic, int status) {
            if (from == gatt) {
                completeOperation(READ, status, characteristic.getValue());
            }
        }

        // also called for a write without response, once the system has accepted it
        @Override
        public void onCharacteristicWrite(BluetoothGatt from, BluetoothGattCharacteristic characteristic, int status) {
            if (from == gatt) {
                completeOperation(WRITE, status, new byte[0]);
            }
        }

        @Override
        public void onDescriptorWrite(BluetoothGatt from, BluetoothGattDescriptor descriptor, int status) {
            if (from == gatt) {
                completeOperation(SUBSCRIBE, status, new byte[0]);
            }
        }

        // Android 13 and later, with the value of this notification
        @Override
        public void onCharacteristicChanged(BluetoothGatt from, BluetoothGattCharacteristic characteristic,
                                            byte[] value) {
            writeNotification(from, characteristic, value);
        }

        // before Android 13, where the characteristic may already have the value of the next notification
        @Override
        @SuppressWarnings("deprecation")
        public void onCharacteristicChanged(BluetoothGatt from, BluetoothGattCharacteristic characteristic) {
            writeNotification(from, characteristic, characteristic.getValue());
        }

    };

    // Some devices answer the MTU request late (a Philips Hue light 6 s after the link came up), which would run into
    // the connect timeout of the image. A late answer still sets the MTU. Operations have to wait for it: on Android 13
    // a discovery got no callback if it was started before the answer, and completed in 12 ms if it was started after
    // the answer
    private final Runnable mtuUnanswered = new Runnable() {

        @Override
        public void run() {
            if (!connected && connections.get(id) == DalvikBleConnection.this) {
                Log.i(TAG, "no MTU answer within " + MTU_WAIT_MS + " ms, keeping " + DEFAULT_MTU);
                reportConnected();
            }
        }

    };

    // Without this the operations would wait for the MTU answer forever
    private final Runnable mtuNeverAnswered = new Runnable() {

        @Override
        public void run() {
            if (mtuAsked && connections.get(id) == DalvikBleConnection.this) {
                reportEnd("the device did not answer the MTU request");
            }
        }

    };

    // Ends the connection if the running operation got no callback. Android never sends one for a request that it
    // dropped
    private final Runnable unanswered = new Runnable() {

        @Override
        public void run() {
            if (running != null && connections.get(id) == DalvikBleConnection.this) {
                reportEnd("the device did not answer " + describe(running));
            }
        }

    };

    private static String describe(Operation operation) {
        switch (operation.kind) {
            case DISCOVER:
                return "the service discovery";
            case READ:
                return "the read of " + operation.characteristic;
            case WRITE:
            case WRITE_WITHOUT_RESPONSE:
                return "the write to " + operation.characteristic;
            default:
                return (operation.on ? "the subscription to " : "the end of the subscription to ")
                        + operation.characteristic;
        }
    }

    private void reportConnected() {
        connected = true;
        nativeConnection(id, DONE, null);
    }

    // Call BleConnection.onConnection and onResult in the image (mobile_bluetooth.c)
    private static native void nativeConnection(int connection, int code, String reason);

    private static native void nativeResult(int connection, long request, int code, byte[] value, String reason);

    // Writes into the ring of the connection without entering the image. The time [ns] is from elapsedRealtimeNanos
    private static native void nativeNotification(int connection, int packetId, long nanos, byte[] value);

    private static final class Operation {

        Operation(long request, int kind, String service, String characteristic) {
            this.request = request;
            this.kind = kind;
            this.service = service;
            this.characteristic = characteristic;
        }

        final long request;
        final int kind;
        final String service;
        final String characteristic;
        byte[] value;
        int packetId;
        boolean on;

    }

    // The connections that have a GATT client, by the number of the image. getMaxWriteLength reads them from any thread
    private static final Map<Integer, DalvikBleConnection> connections = new ConcurrentHashMap<>();

    private final int id;
    private final Context context;
    private final BluetoothAdapter adapter;
    private BluetoothGatt gatt;
    private boolean connected; // reported to the image
    private boolean mtuAsked; // true until the answer arrives. The operations wait for it
    private volatile int mtu = DEFAULT_MTU;
    private final ArrayDeque<Operation> operations = new ArrayDeque<>(); // waiting behind the running one
    private Operation running;
    // By the instance id of the characteristic, which stays the same when another discovery creates new objects
    private final SparseIntArray packetIds = new SparseIntArray();

    private static final String TAG = "mobile-bluetooth";
    private static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private static final int MTU = 517, DEFAULT_MTU = 23, ATT_HEADER = 3, MAX_VALUE = 512;
    private static final long MTU_WAIT_MS = 2000; // an answer takes a few connection intervals, well below a second
    // A callback that takes longer never comes, except for the ATT timeout of the stack after 30 s
    private static final long ANSWER_WAIT_MS = 10_000;
    // The ATT timeout of the stack, since the weak Hue light answered the MTU request only after 6.3 s
    private static final long MTU_ANSWER_MS = 30_000;

    // Operation kinds
    private static final int DISCOVER = 0, READ = 1, WRITE = 2, WRITE_WITHOUT_RESPONSE = 3, SUBSCRIBE = 4;

    // BleConnection.DONE and the failure codes of MobileBluetooth
    private static final int DONE = -1, UNSUPPORTED = 0, UNAUTHORIZED = 1, BLUETOOTH_OFF = 2, FAILED = 4;

}
