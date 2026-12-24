package us.hebi.mobilefx.example.services;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import us.hebi.mobile.incubator.bluetooth.BleCharacteristic;
import us.hebi.mobile.incubator.bluetooth.BleConnection;
import us.hebi.mobile.incubator.bluetooth.BleService;
import us.hebi.mobile.incubator.bluetooth.MobileBluetooth;
import us.hebi.mobile.incubator.bluetooth.MobileBluetooth.AdapterStateListener;
import us.hebi.mobile.incubator.bluetooth.MobileBluetooth.ScanListener;
import us.hebi.mobile.incubator.bluetooth.ScanFilter;
import us.hebi.mobile.incubator.bluetooth.ScanResult;
import us.hebi.mobile.incubator.bluetooth.ScanSession;
import us.hebi.mobile.incubator.bluetooth.WriteType;
import us.hebi.mobile.platform.MobileServiceException;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

/**
 * Shows the calls of {@code MobileBluetooth}. It asks for the permission, shows the state of the adapter, and scans for
 * all devices nearby. The page lists the first twenty devices, and a tap connects to a device and shows its services.
 * <ul>
 * <li>Read reads the first readable characteristic.
 * <li>Subscribe tries the characteristics that notify or indicate, except for Service Changed, until one accepts the
 * subscription. It counts the packets, which are polled ten times a second.
 * </ul>
 * Everything stops when the page leaves the scene.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
class BluetoothPage extends VBox {

    BluetoothPage() {
        super(24);
        Button ask = new Button("Ask for Bluetooth");
        ask.setOnAction(event -> MobileBluetooth.requestPermission().thenAcceptAsync(
                status -> showResult("bluetooth " + status), Platform::runLater));
        Button state = new Button("Adapter state");
        state.setOnAction(event -> showResult("available " + MobileBluetooth.isAvailable() + ", " + MobileBluetooth.getAdapterState()
                + ", permission " + MobileBluetooth.checkPermission()));
        Button watch = new Button("Watch adapter");
        watch.setOnAction(event -> {
            if (watching == null) {
                watching = current -> showResult("adapter " + current);
                MobileBluetooth.addAdapterStateListener(watching, Platform::runLater);
                watch.setText("Stop watching");
            } else {
                stopWatching();
                watch.setText("Watch adapter");
            }
        });
        scan.setOnAction(event -> {
            if (session == null || !session.isOpen()) {
                heard.clear();
                devices.getChildren().clear();
                session = MobileBluetooth.scan(ScanFilter.ALL, listener, Platform::runLater);
                scan.setText("Stop scan");
                showResult("scanning, tap a device to connect");
            } else {
                stopScan();
                showResult("scan stopped after " + heard.size() + " devices");
            }
        });
        read.setOnAction(event -> connection.read(readable[0], readable[1]).whenCompleteAsync((value, failure) -> showResult(
                failure == null ? "read " + HexFormat.of().formatHex(value) : "read failed: " + describe(failure)),
                Platform::runLater));
        subscribe.setOnAction(event -> {
            if (polling.getStatus() == Animation.Status.RUNNING) {
                polling.stop();
                connection.unsubscribe(notifying[0], notifying[1]);
                subscribe.setText("Subscribe");
                return;
            }
            subscribe.setDisable(true);
            subscribe(0);
        });
        disconnect.setOnAction(event -> {
            disconnect();
            showResult("disconnected");
        });
        polling.setCycleCount(Animation.INDEFINITE);
        resetConnectionControls();

        said.setWrapText(true);
        services.setWrapText(true);
        getChildren().addAll(new FlowPane(12, 12, ask, state, watch, scan), said, devices,
                new FlowPane(12, 12, read, subscribe, disconnect), services);
        sceneProperty().addListener((property, old, scene) -> {
            if (scene == null) {
                stopWatching();
                stopScan();
                disconnect();
                watch.setText("Watch adapter");
            }
        });
    }

    private void stopWatching() {
        if (watching != null) {
            MobileBluetooth.removeAdapterStateListener(watching);
            watching = null;
        }
    }

    private void stopScan() {
        if (session != null) {
            session.close();
            session = null;
        }
        scan.setText("Scan");
    }

    // Runs on the FX thread. Every device has a button in the order in which the devices were found. The buttons never
    // move, so that they are easy to tap. Only the text gets updated with new results.
    private void onResult(ScanResult result) {
        String id = result.getDeviceId();
        if (heard.put(id, result) == null && devices.getChildren().size() < 20) {
            Button connect = new Button();
            connect.setUserData(id);
            connect.setOnAction(event -> connect(heard.get(id)));
            devices.getChildren().add(connect);
        }
        for (Node node : devices.getChildren()) {
            if (id.equals(node.getUserData())) {
                ((Button) node).setText(result.getRssi() + " dBm " + getName(result)
                        + (result.getServices().isEmpty() ? "" : " " + result.getServices())
                        + (result.getManufacturerData().isEmpty() ? ""
                        : " companies " + result.getManufacturerData().keySet()));
            }
        }
        said.setText(heard.size() + " devices, thread " + Thread.currentThread().getName() + ", tap one to connect");
    }

    private void connect(ScanResult device) {
        stopScan();
        disconnect();
        devices.getChildren().clear();
        showResult("connecting to " + getName(device));
        connecting = MobileBluetooth.connect(device.getDeviceId());
        connecting.whenCompleteAsync((opened, failure) -> {
            if (failure instanceof CancellationException) {
                return; // the page has disconnected in the meantime
            }
            connecting = null;
            if (failure != null) {
                showResult("connect failed: " + describe(failure));
                return;
            }
            connection = opened;
            connection.addDisconnectListener(reason -> {
                disconnect();
                showResult("disconnected: " + reason.getReason() + ", " + reason.getMessage());
            }, Platform::runLater);
            disconnect.setDisable(false);
            showResult("connected to " + getName(device) + ", write up to " + connection.getMaxWriteLength(WriteType.WITHOUT_RESPONSE)
                    + " bytes without response, discovering");
            connection.discoverServices().whenCompleteAsync((found, failed) -> showServices(opened, found, failed),
                    Platform::runLater);
        }, Platform::runLater);
    }

    // tries the candidates, starting at the index, until one accepts the subscription
    private void subscribe(int index) {
        BleConnection subscribing = connection;
        UUID[] candidate = notifiable.get(index);
        subscribing.subscribe(candidate[0], candidate[1], PACKET_ID).whenCompleteAsync((none, failure) -> {
            if (connection != subscribing) {
                return;
            }
            if (failure != null) {
                showResult("subscribe to " + candidate[1] + " failed: " + describe(failure));
                if (index + 1 < notifiable.size()) {
                    subscribe(index + 1);
                } else {
                    subscribe.setDisable(false);
                    if (notifiable.size() > 1) {
                        showResult("subscribe failed for all " + notifiable.size() + ", the last: " + describe(failure));
                    }
                }
                return;
            }
            showResult("subscribed to " + candidate[1]);
            subscribe.setDisable(false);
            notifying = candidate;
            packets = 0;
            polling.play();
            subscribe.setText("Unsubscribe");
        }, Platform::runLater);
    }

    // Results of an earlier connection can still arrive after a new one was opened, so they are ignored.
    private void showServices(BleConnection discovered, List<BleService> found, Throwable failure) {
        if (discovered != connection) {
            return;
        }
        if (failure != null) {
            showResult("discovery failed: " + describe(failure));
            return;
        }
        StringBuilder text = new StringBuilder();
        for (BleService service : found) {
            text.append(service.getUuid()).append('\n');
            for (BleCharacteristic characteristic : service.getCharacteristics()) {
                text.append("    ").append(characteristic).append('\n');
                if (readable == null && characteristic.canRead()) {
                    readable = new UUID[]{service.getUuid(), characteristic.getUuid()};
                }
                // Service Changed indicates as well, but its CCCD belongs to the Bluetooth stack of the system
                if ((characteristic.canNotify() || characteristic.canIndicate())
                        && !characteristic.getUuid().equals(SERVICE_CHANGED)) {
                    notifiable.add(new UUID[]{service.getUuid(), characteristic.getUuid()});
                }
            }
        }
        services.setText(text.toString());
        read.setDisable(readable == null);
        subscribe.setDisable(notifiable.isEmpty());
        showResult(found.size() + " services " + found.stream().map(BleService::getUuid).toList()
                + (readable == null ? ", none readable" : "") + (notifiable.isEmpty() ? ", none notifies" : ""));
    }

    // Runs on the FX thread every 100 ms while subscribed, and reads the packets that have arrived since the last call.
    private void poll() {
        int read;
        while (connection != null && (read = connection.readNotifications(buffer.clear(), 0, TimeUnit.MILLISECONDS)) > 0) {
            packets += read;
        }
        if (connection != null) {
            said.setText(packets + " packets, " + connection.getDroppedNotifications() + " dropped");
        }
    }

    // closes the connection or cancels the attempt, without a message
    private void disconnect() {
        if (connecting != null) {
            connecting.cancel(false);
            connecting = null;
        }
        if (connection != null) {
            connection.close();
            connection = null;
        }
        resetConnectionControls();
    }

    private void resetConnectionControls() {
        polling.stop();
        readable = null;
        notifiable.clear();
        notifying = null;
        services.setText("");
        subscribe.setText("Subscribe");
        read.setDisable(true);
        subscribe.setDisable(true);
        disconnect.setDisable(true);
    }

    private void showResult(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private static String getName(ScanResult device) {
        return device.getName() != null ? device.getName() : device.getDeviceId();
    }

    private static String describe(Throwable failure) {
        Throwable cause = failure instanceof CompletionException && failure.getCause() != null ? failure.getCause() : failure;
        return cause instanceof MobileServiceException
                ? ((MobileServiceException) cause).getReason() + ", " + cause.getMessage()
                : cause.toString();
    }

    private final Label said = new Label();
    private final Label services = new Label();
    private final VBox devices = new VBox(8);
    private final Button scan = new Button("Scan");
    private final Button read = new Button("Read");
    private final Button subscribe = new Button("Subscribe");
    private final Button disconnect = new Button("Disconnect");
    private final Timeline polling = new Timeline(new KeyFrame(Duration.millis(100), event -> poll()));
    private final ByteBuffer buffer = ByteBuffer.allocateDirect(16 * 1024).order(ByteOrder.LITTLE_ENDIAN);
    private final Map<String, ScanResult> heard = new HashMap<>();
    private final ScanListener listener = new ScanListener() {

        @Override
        public void onScanResult(ScanResult result) {
            onResult(result);
        }

        @Override
        public void onScanFailed(MobileServiceException failure) {
            stopScan();
            showResult("scan failed: " + failure.getReason() + ", " + failure.getMessage());
        }

    };
    private AdapterStateListener watching;
    private ScanSession session;
    private CompletableFuture<BleConnection> connecting;
    private BleConnection connection;
    private UUID[] readable; // service and characteristic, or null if there is none
    private final List<UUID[]> notifiable = new ArrayList<>(); // in the order they were discovered
    private UUID[] notifying; // the one with the subscription
    private long packets;

    private static final int PACKET_ID = 1;
    private static final UUID SERVICE_CHANGED = UUID.fromString("00002a05-0000-1000-8000-00805f9b34fb");

}
