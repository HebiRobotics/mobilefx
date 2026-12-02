package us.hebi.mobilefx.example.services;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import us.hebi.mobile.bluetooth.MobileBluetooth;
import us.hebi.mobile.bluetooth.MobileBluetooth.AdapterStateListener;
import us.hebi.mobile.bluetooth.MobileBluetooth.ScanListener;
import us.hebi.mobile.bluetooth.ScanFilter;
import us.hebi.mobile.bluetooth.ScanResult;
import us.hebi.mobile.bluetooth.ScanSession;
import us.hebi.mobile.platform.MobileServiceException;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * MobileBluetooth: asks for the permission, shows and watches the adapter's state, and scans for
 * all devices nearby, listing the strongest ones. The scan and the watch stop when the page leaves
 * the scene.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
class BluetoothPage extends VBox {

    BluetoothPage() {
        super(24);
        Button ask = new Button("Ask for Bluetooth");
        ask.setOnAction(event -> MobileBluetooth.requestPermission().thenAcceptAsync(
                status -> say("bluetooth " + status), Platform::runLater));
        Button state = new Button("Adapter state");
        state.setOnAction(event -> say("available " + MobileBluetooth.isAvailable() + ", " + MobileBluetooth.getAdapterState()
                + ", permission " + MobileBluetooth.checkPermission()));
        Button watch = new Button("Watch adapter");
        watch.setOnAction(event -> {
            if (watching == null) {
                watching = current -> say("adapter " + current);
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
                session = MobileBluetooth.scan(ScanFilter.ALL, listener, Platform::runLater);
                scan.setText("Stop scan");
                say("scanning");
            } else {
                stopScan();
                scan.setText("Scan");
                say("scan stopped after " + heard.size() + " devices");
            }
        });

        said.setWrapText(true);
        getChildren().addAll(new FlowPane(12, 12, ask, state, watch, scan), said);
        sceneProperty().addListener((property, old, scene) -> {
            if (scene == null) {
                stopWatching();
                stopScan();
                watch.setText("Watch adapter");
                scan.setText("Scan");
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
    }

    // The FX thread: the ten strongest of the devices heard since the start
    private void onResult(ScanResult result) {
        heard.put(result.getDeviceId(), result);
        String list = heard.values().stream()
                .sorted(Comparator.comparingInt(ScanResult::getRssi).reversed())
                .limit(10)
                .map(device -> device.getRssi() + " dBm " + (device.getName() != null ? device.getName() : device.getDeviceId())
                        + (device.getServices().isEmpty() ? "" : " " + device.getServices())
                        + (device.getManufacturerData().isEmpty() ? "" : " companies " + device.getManufacturerData().keySet()))
                .collect(Collectors.joining("\n"));
        said.setText(heard.size() + " devices, thread " + Thread.currentThread().getName() + "\n" + list);
    }

    private void say(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private final Label said = new Label();
    private final Button scan = new Button("Scan");
    private final Map<String, ScanResult> heard = new HashMap<>();
    private final ScanListener listener = new ScanListener() {

        @Override
        public void onScanResult(ScanResult result) {
            onResult(result);
        }

        @Override
        public void onScanFailed(MobileServiceException failure) {
            stopScan();
            scan.setText("Scan");
            say("scan failed: " + failure.getReason() + ", " + failure.getMessage());
        }

    };
    private AdapterStateListener watching;
    private ScanSession session;

}
