package us.hebi.mobilefx.maps;

import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Point2D;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Markers start as the platforms' markers, get an id per map that their removal drops, share one icon per image and scale, are
 * on one map at a time, and their taps and drags reach the handlers after the drag's coordinate until the close. The
 * selected marker is one on the map, which the platform's taps select and its deselections clear
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class MapMarkerTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @Test
    public void markersStartAsThePlatformsMarkers() {
        var marker = new MapMarker(OFFICE);
        assertEquals(OFFICE, marker.getCoordinate());
        assertNull(marker.getTitle());
        assertNull(marker.getSnippet());
        assertNull(marker.getIcon(), "the platform's pin");
        assertEquals(new Point2D(0.5, 1), marker.getAnchor());
        assertFalse(marker.isDraggable());
        assertTrue(marker.isVisible());
        assertThrows(NullPointerException.class, () -> new MapMarker(null));
    }

    @Test
    public void markersGetAnIdPerMapUntilTheyLeave() {
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var first = new MapMarker(OFFICE);
            var second = new MapMarker(STADIUM);
            map.getMarkers().addAll(first, second);
            assertSame(map, first.map);
            assertEquals(1, first.id);
            assertEquals(2, second.id);

            var third = new MapMarker(STADIUM);
            map.getMarkers().set(0, third);
            assertNull(first.map, "replaced");
            assertEquals(0, first.id);
            assertEquals(3, third.id);

            map.getMarkers().add(first);
            assertEquals(4, first.id, "a new id for the platform's new marker");
            map.getMarkers().remove(second);
            assertNull(second.map);
            assertEquals(List.of(third, first), map.getMarkers());

            map.getMarkers().set(0, third);
            assertEquals(3, third.id, "set to itself keeps the marker");
        });
    }

    @Test
    public void markersShareTheIconOfAnImage() {
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var pin = new WritableImage(24, 32);
            var markers = new ArrayList<MapMarker>();
            for (int i = 0; i < 3; i++) {
                var marker = new MapMarker(OFFICE);
                marker.setIcon(pin);
                markers.add(marker);
            }
            map.getMarkers().addAll(markers);
            var icon = markers.get(0).nativeIcon;
            assertNotNull(icon);
            assertSame(icon, markers.get(2).nativeIcon, "one icon for the image");
            assertEquals(3, icon.users);

            markers.get(0).setIcon(new WritableImage(8, 8));
            assertNotSame(icon, markers.get(0).nativeIcon);
            assertEquals(2, icon.users);
            markers.get(1).setIcon(null);
            assertNull(markers.get(1).nativeIcon, "the platform's pin");
            map.getMarkers().remove(markers.get(2));
            assertEquals(0, icon.users, "dropped with its last marker");

            markers.get(2).setIcon(pin);
            map.getMarkers().add(markers.get(2));
            assertNotSame(icon, markers.get(2).nativeIcon, "sent again");
        });
    }

    @Test
    public void anImageAtAnotherScaleIsAnotherIcon() {
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var label = new WritableImage(66, 96);
            var sharp = new MapMarker(OFFICE);
            sharp.setIcon(label);
            sharp.setIconScale(3);
            var plain = new MapMarker(OFFICE);
            plain.setIcon(label);
            map.getMarkers().addAll(sharp, plain);
            assertEquals(3, sharp.nativeIcon.key.scale());
            assertEquals(1, plain.nativeIcon.key.scale(), "1 by default");
            assertNotSame(sharp.nativeIcon, plain.nativeIcon);

            var icon = sharp.nativeIcon;
            plain.setIconScale(3);
            assertSame(icon, plain.nativeIcon, "one icon for the image at a scale");
            assertEquals(2, icon.users);
            sharp.setIconScale(0);
            assertEquals(1, sharp.nativeIcon.key.scale(), "not above 0 as 1");
            assertEquals(1, icon.users);
        });
    }

    @Test
    public void aMarkerIsOnOneMapAtATime() {
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var other = new MapView();
            var marker = new MapMarker(OFFICE);
            map.getMarkers().add(marker);
            assertThrows(IllegalArgumentException.class, () -> other.getMarkers().add(marker));
            assertThrows(IllegalArgumentException.class, () -> map.getMarkers().add(marker), "twice on one map");
            assertThrows(NullPointerException.class, () -> map.getMarkers().add(null));
            var stadium = new MapMarker(STADIUM);
            other.getMarkers().add(stadium);
            assertThrows(IllegalArgumentException.class, () -> map.getMarkers().set(0, stadium));
            assertEquals(List.of(marker), map.getMarkers(), "nothing changed");
            assertEquals(List.of(stadium), other.getMarkers());
            assertSame(map, marker.map);

            map.getMarkers().clear();
            other.getMarkers().add(marker);
            assertSame(other, marker.map);
        });
    }

    @Test
    public void thePlatformsTapsAndDragsReachTheHandlersUntilTheClose() {
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var marker = new MapMarker(OFFICE);
            marker.setDraggable(true);
            map.getMarkers().add(marker);
            var handled = new ArrayList<String>();
            map.addEventHandler(MapMarkerEvent.ANY, event -> {
                assertSame(marker, event.getMarker());
                handled.add(event.getEventType() + " " + marker.getCoordinate().getLatitude());
            });
            var properties = new ArrayList<String>();
            map.setOnMarkerClicked(event -> properties.add("clicked"));
            map.setOnMarkerDragStarted(event -> properties.add("started"));
            map.setOnMarkerDrag(event -> properties.add("drag"));
            map.setOnMarkerDragEnded(event -> properties.add("ended"));

            map.markerEvent(0, marker.id, 0, 0);
            map.markerEvent(1, marker.id, 40.45, -79.95);
            map.markerEvent(2, marker.id, 40.44, -79.95);
            map.markerEvent(3, marker.id, 40.43, -79.95);
            map.markerEvent(0, 99, 0, 0);
            assertEquals(List.of("MARKER_CLICKED 40.4589", "MARKER_DRAG_STARTED 40.45", "MARKER_DRAG 40.44",
                    "MARKER_DRAG_ENDED 40.43"), handled);
            assertEquals(List.of("clicked", "started", "drag", "ended"), properties);
            assertEquals(new LatLng(40.43, -79.95), marker.getCoordinate());

            map.close();
            map.markerEvent(0, marker.id, 0, 0);
            map.markerEvent(2, marker.id, 0, 0);
            assertEquals(4, handled.size(), "nothing once closed");
            assertEquals(new LatLng(40.43, -79.95), marker.getCoordinate());
            assertEquals(List.of(marker), map.getMarkers(), "the list stays");
            marker.setTitle("Office");
            map.getMarkers().remove(marker);
            assertNull(marker.map);
        });
    }

    @Test
    public void theSelectedMarkerIsOneOnTheMap() {
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var office = new MapMarker(OFFICE);
            var stadium = new MapMarker(STADIUM);
            map.getMarkers().addAll(office, stadium);
            map.setSelectedMarker(office);
            assertSame(office, map.getSelectedMarker());
            assertThrows(IllegalArgumentException.class, () -> map.setSelectedMarker(new MapMarker(OFFICE)));
            assertSame(office, map.getSelectedMarker());
            map.setSelectedMarker(null);
            assertNull(map.getSelectedMarker());

            map.setSelectedMarker(stadium);
            map.getMarkers().remove(stadium);
            assertNull(map.getSelectedMarker(), "removed with its marker");

            var other = new MapView();
            var elsewhere = new MapMarker(STADIUM);
            other.getMarkers().add(elsewhere);
            map.setSelectedMarker(office);
            var source = new SimpleObjectProperty<MapMarker>(office);
            map.selectedMarkerProperty().bind(source);
            source.set(elsewhere); // the binding's exception goes to the uncaught handler
            assertFalse(map.selectedMarkerProperty().isBound(), "bound to another map's");
            assertSame(office, map.getSelectedMarker());

            map.selectedMarkerProperty().bind(new SimpleObjectProperty<>(office));
            map.getMarkers().remove(office);
            assertFalse(map.selectedMarkerProperty().isBound(), "removed while bound to it");
            assertNull(map.getSelectedMarker());
            assertFalse(map.getMarkers().contains(office));
        });
    }

    @Test
    public void thePlatformsTapsSelectAndItsDeselectionsClear() {
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var office = new MapMarker(OFFICE);
            var stadium = new MapMarker(STADIUM);
            map.getMarkers().addAll(office, stadium);
            var handled = new ArrayList<String>();
            map.addEventHandler(MapMarkerEvent.ANY, event -> handled.add(event.getEventType() + " "
                    + (map.getSelectedMarker() == event.getMarker())));

            map.markerEvent(0, office.id, 0, 0);
            assertSame(office, map.getSelectedMarker());
            map.markerEvent(4, stadium.id, 0, 0);
            assertSame(office, map.getSelectedMarker(), "another marker's deselection");
            map.markerEvent(4, office.id, 0, 0);
            assertNull(map.getSelectedMarker());
            assertEquals(List.of("MARKER_CLICKED true"), handled, "selected before the click, no deselection event");
            assertEquals(OFFICE, office.getCoordinate());
        });
    }

    private static final LatLng OFFICE = new LatLng(40.4589, -79.9584);
    private static final LatLng STADIUM = new LatLng(40.4468, -80.0158);

}
