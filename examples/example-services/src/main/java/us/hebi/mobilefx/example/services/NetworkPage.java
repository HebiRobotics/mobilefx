package us.hebi.mobilefx.example.services;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import us.hebi.mobile.network.MobileConnectivity;
import us.hebi.mobile.network.MobileConnectivity.NetworkState;
import us.hebi.mobile.network.MobileNetwork;

import java.io.IOException;
import java.net.DatagramSocket;
import java.nio.channels.DatagramChannel;
import java.util.function.Consumer;

/**
 * Shows the calls of {@code MobileNetwork} and {@code MobileConnectivity}. It takes and releases the multicast lock,
 * and sets the size of the receive buffer of a socket and of the socket of a channel. It also shows the state of the
 * network and can watch it for changes.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
class NetworkPage extends VBox {

    NetworkPage() {
        super(24);
        Button acquire = new Button("Take lock");
        acquire.setOnAction(event -> {
            MobileNetwork.setMulticastEnabled(true);
            showResult("multicast lock taken");
        });
        Button release = new Button("Release lock");
        release.setOnAction(event -> {
            MobileNetwork.setMulticastEnabled(false);
            showResult("multicast lock released");
        });

        Button socket = new Button("Socket buffer");
        socket.setOnAction(event -> {
            try (DatagramSocket udp = new DatagramSocket()) {
                showResult("socket " + enlargeReceiveBuffer(udp));
            } catch (IOException e) {
                showResult("socket failed " + e);
            }
        });
        Button channel = new Button("Channel buffer");
        channel.setOnAction(event -> {
            try (DatagramChannel udp = DatagramChannel.open()) {
                showResult("channel " + enlargeReceiveBuffer(udp.socket()));
            } catch (IOException e) {
                showResult("channel failed " + e);
            }
        });

        Button state = new Button("Network state");
        state.setOnAction(event -> showResult("available " + MobileConnectivity.isAvailable() + ", " + MobileConnectivity.getState()));
        Button watch = new Button("Watch network");
        watch.setOnAction(event -> {
            if (watching == null) {
                watching = current -> showResult("network " + current);
                MobileConnectivity.addStateListener(watching, Platform::runLater);
                watch.setText("Stop watching");
            } else {
                stopWatching();
                watch.setText("Watch network");
            }
        });

        said.setWrapText(true);
        getChildren().addAll(new FlowPane(12, 12, acquire, release, socket, channel, state, watch), said);
        sceneProperty().addListener((property, old, scene) -> {
            if (scene == null) {
                stopWatching();
                watch.setText("Watch network");
            }
        });
    }

    private void stopWatching() {
        if (watching != null) {
            MobileConnectivity.removeStateListener(watching);
            watching = null;
        }
    }

    // calls the method of the JDK first, to compare the result with MobileNetwork
    private static String enlargeReceiveBuffer(DatagramSocket socket) throws IOException {
        int before = socket.getReceiveBufferSize();
        socket.setReceiveBufferSize(BUFFER_BYTES);
        int jdk = socket.getReceiveBufferSize();
        int granted = MobileNetwork.setReceiveBufferSize(socket, BUFFER_BYTES);
        return "buffer " + before / 1024 + " KB, asked for " + BUFFER_BYTES / 1024 + " KB, the JDK set " + jdk / 1024
                + " KB, the module " + granted / 1024 + " KB";
    }

    // prints the text for the console and shows it for a screenshot
    private void showResult(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private final Label said = new Label();
    private Consumer<NetworkState> watching;

    private static final int BUFFER_BYTES = 2 * 1024 * 1024;

}
