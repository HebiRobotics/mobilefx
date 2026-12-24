package us.hebi.mobile.network;

import org.junit.jupiter.api.Test;
import us.hebi.mobile.network.MobileConnectivity.NetworkState;
import us.hebi.mobile.network.MobileConnectivity.Status;
import us.hebi.mobile.network.MobileConnectivity.Transport;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public class MobileConnectivityTest {

    @Test
    public void stateFromTheNativesBits() {
        NetworkState state = NetworkState.of(1 | 1 << 1 | 1 << 4 | 1 << 7);
        assertEquals(Status.CONNECTED, state.getStatus());
        assertTrue(state.isMetered());
        assertFalse(state.isConstrained());
        assertEquals(EnumSet.of(Transport.WIFI, Transport.VPN), state.getTransports());
        assertThrows(UnsupportedOperationException.class, () -> state.getTransports().add(Transport.OTHER));

        NetworkState none = NetworkState.of(0);
        assertEquals(Status.DISCONNECTED, none.getStatus());
        assertTrue(none.getTransports().isEmpty());
        assertTrue(NetworkState.of(1 << 2).isConstrained());
        assertEquals(EnumSet.of(Transport.CELLULAR, Transport.ETHERNET, Transport.OTHER),
                NetworkState.of(1 << 5 | 1 << 6 | 1 << 8).getTransports());

        NetworkState blocked = NetworkState.of(1 << 1 | 1 << 3 | 1 << 5);
        assertEquals(Status.BLOCKED, blocked.getStatus());
        assertTrue(blocked.isMetered());
        assertEquals(EnumSet.of(Transport.CELLULAR), blocked.getTransports());
    }

    @Test
    public void statesAreValues() {
        NetworkState state = NetworkState.of(1 | 1 << 4);
        assertEquals(state, NetworkState.of(1 | 1 << 4));
        assertEquals(state.hashCode(), NetworkState.of(1 | 1 << 4).hashCode());
        assertNotEquals(state, NetworkState.of(1 | 1 << 5));
        assertNotEquals(state, NetworkState.of(1 | 1 << 1 | 1 << 4));
        assertNotEquals(state, NetworkState.of(1 << 4));
        assertNotEquals(state, NetworkState.of(1 << 3 | 1 << 4));
    }

    @Test
    public void desktopReadsTheInterfaces() {
        assertFalse(MobileConnectivity.isAvailable());
        NetworkState state = MobileConnectivity.getState();
        assertFalse(state.isMetered());
        assertFalse(state.isConstrained());
        assertEquals(state.getStatus() == Status.CONNECTED ? Set.of(Transport.OTHER) : Set.of(), state.getTransports());
    }

    @Test
    public void listenersGetTheFirstStateThenEachNewOne() {
        NetworkState desktop = MobileConnectivity.getState();
        NetworkState cellular = NetworkState.of(1 | 1 << 1 | 1 << 5);
        List<NetworkState> states = new ArrayList<>();
        Consumer<NetworkState> listener = states::add;
        MobileConnectivity.addStateListener(listener, Runnable::run);
        try {
            assertEquals(List.of(), states);
            MobileConnectivity.deliverState(desktop);
            assertEquals(List.of(desktop), states);
            assertEquals(desktop, MobileConnectivity.getState());

            MobileConnectivity.deliverState(desktop);
            MobileConnectivity.deliverState(cellular);
            MobileConnectivity.deliverState(NetworkState.of(1 | 1 << 1 | 1 << 5));
            assertEquals(List.of(desktop, cellular), states);
            assertEquals(cellular, MobileConnectivity.getState());
        } finally {
            MobileConnectivity.removeStateListener(listener);
        }

        MobileConnectivity.deliverState(desktop);
        assertEquals(List.of(desktop, cellular), states);
        assertEquals(desktop, MobileConnectivity.getState());
    }

    @Test
    public void aNewListenerStartsWithTheFirstReport() {
        NetworkState cellular = NetworkState.of(1 | 1 << 1 | 1 << 5);
        List<NetworkState> states = new ArrayList<>();
        Consumer<NetworkState> listener = states::add;
        MobileConnectivity.addStateListener(listener, Runnable::run);
        MobileConnectivity.deliverState(cellular);
        MobileConnectivity.removeStateListener(listener);

        MobileConnectivity.addStateListener(listener, Runnable::run);
        try {
            MobileConnectivity.deliverState(cellular);
            assertEquals(List.of(cellular, cellular), states);
        } finally {
            MobileConnectivity.removeStateListener(listener);
        }
    }

    @Test
    public void aLaterListenerGetsTheCurrentStateThroughItsExecutor() {
        NetworkState cellular = NetworkState.of(1 | 1 << 1 | 1 << 5);
        Consumer<NetworkState> first = state -> {
        };
        List<NetworkState> states = new ArrayList<>();
        List<Runnable> queued = new ArrayList<>();
        Consumer<NetworkState> later = states::add;
        MobileConnectivity.addStateListener(first, Runnable::run);
        try {
            MobileConnectivity.deliverState(cellular);
            MobileConnectivity.addStateListener(later, queued::add);
            assertEquals(List.of(), states);
            assertEquals(1, queued.size());
            queued.get(0).run();
            assertEquals(List.of(cellular), states);
        } finally {
            MobileConnectivity.removeStateListener(later);
            MobileConnectivity.removeStateListener(first);
        }
    }

}
