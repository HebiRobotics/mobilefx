package us.hebi.mobile.network;

import org.junit.jupiter.api.Test;
import us.hebi.mobile.network.MobileConnectivity.NetworkState;
import us.hebi.mobile.network.MobileConnectivity.NetworkStateListener;
import us.hebi.mobile.network.MobileConnectivity.Transport;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public class MobileConnectivityTest {

    @Test
    public void stateFromTheNativesBits() {
        NetworkState state = NetworkState.of(1 | 1 << 1 | 1 << 3 | 1 << 6);
        assertTrue(state.isConnected());
        assertTrue(state.isMetered());
        assertFalse(state.isConstrained());
        assertEquals(EnumSet.of(Transport.WIFI, Transport.VPN), state.getTransports());
        assertThrows(UnsupportedOperationException.class, () -> state.getTransports().add(Transport.OTHER));

        NetworkState none = NetworkState.of(0);
        assertFalse(none.isConnected());
        assertTrue(none.getTransports().isEmpty());
        assertTrue(NetworkState.of(1 << 2).isConstrained());
        assertEquals(EnumSet.of(Transport.CELLULAR, Transport.ETHERNET, Transport.OTHER),
                NetworkState.of(1 << 4 | 1 << 5 | 1 << 7).getTransports());
    }

    @Test
    public void statesAreValues() {
        NetworkState state = NetworkState.of(1 | 1 << 3);
        assertEquals(state, NetworkState.of(1 | 1 << 3));
        assertEquals(state.hashCode(), NetworkState.of(1 | 1 << 3).hashCode());
        assertNotEquals(state, NetworkState.of(1 | 1 << 4));
        assertNotEquals(state, NetworkState.of(1 | 1 << 1 | 1 << 3));
        assertNotEquals(state, NetworkState.of(1 << 3));
    }

    @Test
    public void desktopReadsTheInterfaces() {
        assertFalse(MobileConnectivity.isAvailable());
        NetworkState state = MobileConnectivity.getState();
        assertFalse(state.isMetered());
        assertFalse(state.isConstrained());
        assertEquals(state.isConnected() ? Set.of(Transport.OTHER) : Set.of(), state.getTransports());
    }

    @Test
    public void listenersGetTheFirstStateThenEachNewOne() {
        NetworkState desktop = MobileConnectivity.getState();
        NetworkState cellular = NetworkState.of(1 | 1 << 1 | 1 << 4);
        List<NetworkState> states = new ArrayList<>();
        NetworkStateListener listener = states::add;
        MobileConnectivity.addListener(listener, Runnable::run);
        try {
            assertEquals(List.of(), states);
            MobileConnectivity.update(desktop);
            assertEquals(List.of(desktop), states);
            assertEquals(desktop, MobileConnectivity.getState());

            MobileConnectivity.update(desktop);
            MobileConnectivity.update(cellular);
            MobileConnectivity.update(NetworkState.of(1 | 1 << 1 | 1 << 4));
            assertEquals(List.of(desktop, cellular), states);
            assertEquals(cellular, MobileConnectivity.getState());
        } finally {
            MobileConnectivity.removeListener(listener);
        }

        MobileConnectivity.update(desktop);
        assertEquals(List.of(desktop, cellular), states);
        assertEquals(desktop, MobileConnectivity.getState());
    }

    @Test
    public void aNewWatchStartsWithTheFirstReport() {
        NetworkState cellular = NetworkState.of(1 | 1 << 1 | 1 << 4);
        List<NetworkState> states = new ArrayList<>();
        NetworkStateListener listener = states::add;
        MobileConnectivity.addListener(listener, Runnable::run);
        MobileConnectivity.update(cellular);
        MobileConnectivity.removeListener(listener);

        MobileConnectivity.addListener(listener, Runnable::run);
        try {
            MobileConnectivity.update(cellular);
            assertEquals(List.of(cellular, cellular), states);
        } finally {
            MobileConnectivity.removeListener(listener);
        }
    }

    @Test
    public void aLaterListenerGetsTheCurrentStateThroughItsExecutor() {
        NetworkState cellular = NetworkState.of(1 | 1 << 1 | 1 << 4);
        NetworkStateListener first = state -> {
        };
        List<NetworkState> states = new ArrayList<>();
        List<Runnable> queued = new ArrayList<>();
        NetworkStateListener later = states::add;
        MobileConnectivity.addListener(first, Runnable::run);
        try {
            MobileConnectivity.update(cellular);
            MobileConnectivity.addListener(later, queued::add);
            assertEquals(List.of(), states);
            assertEquals(1, queued.size());
            queued.get(0).run();
            assertEquals(List.of(cellular), states);
        } finally {
            MobileConnectivity.removeListener(later);
            MobileConnectivity.removeListener(first);
        }
    }

}
