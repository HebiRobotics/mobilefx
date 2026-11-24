package us.hebi.mobilefx.maps;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A burst of marker and shape changes reaches the platform as one send per property or shape, none for one that left
 * the map or without a view, and a flush sends at once
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class UnsentWritesTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @Test
    public void markerBurstSendsEachPropertyOnce() {
        var sent = new ArrayList<String>();
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var writes = new UnsentWrites(map, record(sent));
            var marker = new MapMarker(new LatLng(0, 0));
            map.getMarkers().add(marker);
            for (int i = 1; i <= 3; i++) {
                marker.setCoordinate(new LatLng(i, i));
                writes.markerChanged(marker, MapView.MARKER_COORDINATE);
            }
            marker.setTitle("title");
            writes.markerChanged(marker, MapView.MARKER_TITLE);
            writes.markerChanged(marker, MapView.MARKER_COORDINATE);
        });
        FxTester.runAndWait(() -> {});
        assertEquals(List.of("marker 0 3.0", "marker 5 title"), sent);
    }

    @Test
    public void pointAddsSendOneGeometry() {
        var sent = new ArrayList<String>();
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var writes = new UnsentWrites(map, record(sent));
            var line = new MapPolyline();
            map.getShapes().add(line);
            for (int i = 0; i < 100; i++) {
                line.getPoints().add(new LatLng(i, i));
                writes.shapeChanged(line, true);
            }
        });
        FxTester.runAndWait(() -> {});
        assertEquals(List.of("shape 100 true false"), sent);
    }

    @Test
    public void removedMarkerSendsNothing() {
        var sent = new ArrayList<String>();
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var writes = new UnsentWrites(map, record(sent));
            var marker = new MapMarker(new LatLng(0, 0));
            map.getMarkers().add(marker);
            writes.markerChanged(marker, MapView.MARKER_VISIBLE);
            map.getMarkers().remove(marker);
        });
        FxTester.runAndWait(() -> {});
        assertEquals(List.of(), sent);
    }

    @Test
    public void markerMovedToAnotherMapSendsThereOnly() {
        var sentA = new ArrayList<String>();
        var sentB = new ArrayList<String>();
        FxTester.runAndWait(() -> {
            var mapA = new MapView();
            var mapB = new MapView();
            var writesA = new UnsentWrites(mapA, record(sentA));
            var writesB = new UnsentWrites(mapB, record(sentB));
            var marker = new MapMarker(new LatLng(0, 0));
            mapA.getMarkers().add(marker);
            writesA.markerChanged(marker, MapView.MARKER_COORDINATE);
            mapA.getMarkers().remove(marker);
            mapB.getMarkers().add(marker);
            marker.setTitle("title");
            writesB.markerChanged(marker, MapView.MARKER_TITLE);
        });
        FxTester.runAndWait(() -> {});
        assertEquals(List.of(), sentA);
        assertEquals(List.of("marker 5 title"), sentB);
    }

    @Test
    public void noViewDropsTheBurst() {
        var sent = new ArrayList<String>();
        var view = new boolean[1];
        var marker = new MapMarker(new LatLng(0, 0));
        var writes = FxTester.runAndWait(() -> {
            var map = new MapView();
            var recorder = record(sent);
            var writer = new UnsentWrites(map, new UnsentWrites.Sender() {
                @Override
                public boolean hasView() {
                    return view[0];
                }

                @Override
                public void sendMarker(MapMarker marker, int property) {
                    recorder.sendMarker(marker, property);
                }

                @Override
                public void sendShape(MapShape shape, boolean geometry, boolean style) {
                    recorder.sendShape(shape, geometry, style);
                }
            });
            map.getMarkers().add(marker);
            writer.markerChanged(marker, MapView.MARKER_COORDINATE);
            return writer;
        });
        FxTester.runAndWait(() -> {});
        FxTester.runAndWait(() -> {
            view[0] = true;
            marker.setTitle("title");
            writes.markerChanged(marker, MapView.MARKER_TITLE);
        });
        FxTester.runAndWait(() -> {});
        assertEquals(List.of("marker 5 title"), sent);
    }

    @Test
    public void flushSendsAtOnce() {
        var sent = new ArrayList<String>();
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var writes = new UnsentWrites(map, record(sent));
            var circle = new MapCircle(new LatLng(0, 0), 10);
            map.getShapes().add(circle);
            writes.shapeChanged(circle, false);
            writes.shapeChanged(circle, true);
            writes.flush();
            assertEquals(List.of("shape 0 true true"), sent);
        });
        FxTester.runAndWait(() -> {});
        assertEquals(List.of("shape 0 true true"), sent);
    }

    @Test
    public void failedSendKeepsLaterWritesGoing() {
        var sent = new ArrayList<String>();
        var line = new MapPolyline();
        var writes = FxTester.runAndWait(() -> {
            var map = new MapView();
            var recorder = record(sent);
            var writer = new UnsentWrites(map, new UnsentWrites.Sender() {
                @Override
                public boolean hasView() {
                    return true;
                }

                @Override
                public void sendMarker(MapMarker marker, int property) {
                    recorder.sendMarker(marker, property);
                }

                @Override
                public void sendShape(MapShape shape, boolean geometry, boolean style) {
                    if (shape instanceof MapCircle) {
                        throw new IllegalStateException("the platform refused the circle");
                    }
                    recorder.sendShape(shape, geometry, style);
                }
            });
            var circle = new MapCircle(new LatLng(0, 0), 10);
            map.getShapes().addAll(circle, line);
            writer.shapeChanged(circle, true);
            writer.shapeChanged(line, true);
            return writer;
        });
        FxTester.runAndWait(() -> {});
        FxTester.runAndWait(() -> {
            line.getPoints().add(new LatLng(1, 1));
            writes.shapeChanged(line, true);
        });
        FxTester.runAndWait(() -> {});
        assertEquals(List.of("shape 1 true false"), sent);
    }

    // a platform that records the sends, the coordinate's latitude, the text or the shape's point count
    private static UnsentWrites.Sender record(List<String> sent) {
        return new UnsentWrites.Sender() {
            @Override
            public boolean hasView() {
                return true;
            }

            @Override
            public void sendMarker(MapMarker marker, int property) {
                sent.add("marker " + property + " " + (property == MapView.MARKER_COORDINATE
                        ? marker.getCoordinate().getLatitude() : marker.getTitle()));
            }

            @Override
            public void sendShape(MapShape shape, boolean geometry, boolean style) {
                int points = shape instanceof MapPolyline line ? line.getPoints().size() : 0;
                sent.add("shape " + points + " " + geometry + " " + style);
            }
        };
    }

}
