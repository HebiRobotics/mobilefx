package us.hebi.graalvm.mobile.example.services;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.mobile.network.MobileNetwork;

import java.io.IOException;
import java.net.DatagramSocket;
import java.nio.channels.DatagramChannel;

/**
 * mobile-network: takes and releases the multicast lock, and asks for a receive buffer on a
 * socket and on a channel's socket.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
class NetworkPage extends VBox {

    NetworkPage() {
        super(24);
        Button acquire = new Button("Take lock");
        acquire.setOnAction(event -> {
            MobileNetwork.acquireMulticastLock();
            say("multicast lock taken");
        });
        Button release = new Button("Release lock");
        release.setOnAction(event -> {
            MobileNetwork.releaseMulticastLock();
            say("multicast lock released");
        });

        Button socket = new Button("Socket buffer");
        socket.setOnAction(event -> {
            try (DatagramSocket udp = new DatagramSocket()) {
                say("socket " + buffer(udp));
            } catch (IOException e) {
                say("socket failed " + e);
            }
        });
        Button channel = new Button("Channel buffer");
        channel.setOnAction(event -> {
            try (DatagramChannel udp = DatagramChannel.open()) {
                say("channel " + buffer(udp.socket()));
            } catch (IOException e) {
                say("channel failed " + e);
            }
        });

        said.setWrapText(true);
        getChildren().addAll(new FlowPane(12, 12, acquire, release, socket, channel), said);
    }

    // The JDK's own call first, which is what the module is measured against
    private static String buffer(DatagramSocket socket) throws IOException {
        int before = socket.getReceiveBufferSize();
        socket.setReceiveBufferSize(BUFFER_BYTES);
        int jdk = socket.getReceiveBufferSize();
        int granted = MobileNetwork.setReceiveBufferSize(socket, BUFFER_BYTES);
        return "buffer " + before / 1024 + " KB, asked for " + BUFFER_BYTES / 1024 + " KB, the JDK set " + jdk / 1024
                + " KB, the module " + granted / 1024 + " KB";
    }

    // For the console and for a screenshot
    private void say(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private final Label said = new Label();

    private static final int BUFFER_BYTES = 2 * 1024 * 1024;

}
