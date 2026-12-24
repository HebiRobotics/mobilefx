package us.hebi.mobilefx.host.diagnostics;

import com.sun.javafx.scene.NodeHelper;
import com.sun.javafx.sg.prism.NGNode;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Region;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.RadialGradient;
import us.hebi.mobilefx.host.internal.diagnostics.RenderCountCollector;
import us.hebi.mobilefx.host.internal.diagnostics.RenderCountCollector.Kind;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Reports the slow paths of Prism for each scene node. They are counted on the render thread and reported on the FX
 * thread. A root pass is one render of a tree from outside any node, i.e., once per dirty region, overlay, or snapshot,
 * so it is not a frame.
 * <p>
 * Experimental, may change or go away in any release.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public final class RenderCounters {

    /** True only in images built with -Dstaticfx.renderCallback=us.hebi.mobilefx.host.diagnostics.RenderCounters */
    public static boolean isEnabled() {
        return false;
    }

    /** Returns and clears the counts, one line per node and kind. The values are per frame if frames is positive. */
    public static String getAndClearCounts(Parent root, String label, int frames) {
        var taken = RenderCountCollector.getAndClear();

        var nodes = new IdentityHashMap<NGNode, Node>();
        collectPeers(root, nodes);
        double divisor = frames > 0 ? frames : 1;
        var lines = new ArrayList<Line>();
        var unmatched = new long[2 * KINDS.length];
        taken.counts().forEach((peer, values) -> {
            Node node = peer == null ? null : nodes.get(peer);
            for (Kind kind : KINDS) {
                long count = values[2 * kind.ordinal()];
                if (count == 0) {
                    continue;
                }
                if (node == null) {
                    unmatched[2 * kind.ordinal()] += count;
                    unmatched[2 * kind.ordinal() + 1] += values[2 * kind.ordinal() + 1];
                } else {
                    lines.add(new Line(kind, count / divisor, values[2 * kind.ordinal() + 1] / 1000.0 / divisor,
                            describePath(node), describeFlags(node)));
                }
            }
        });
        for (Kind kind : KINDS) {
            if (unmatched[2 * kind.ordinal()] != 0) {
                lines.add(new Line(kind, unmatched[2 * kind.ordinal()] / divisor,
                        unmatched[2 * kind.ordinal() + 1] / 1000.0 / divisor, "<unmatched>", "-"));
            }
        }
        lines.sort(Comparator.comparingDouble((Line line) -> -line.kpx)
                .thenComparingDouble(line -> -line.count)
                .thenComparing(line -> line.path));

        var report = new StringBuilder();
        for (Line line : lines) {
            report.append(String.format(Locale.ROOT, "render-counters %s %s %.2f %.2f %s %s%n",
                    label, line.kind.label, line.count, line.kpx, line.path, line.flags));
        }
        report.append(String.format(Locale.ROOT, "render-counters %s summary frames=%d root-passes=%d zero-area=%d%n",
                label, frames, taken.rootPasses(), taken.zeroArea()));
        return report.toString();
    }

    private record Line(Kind kind, double count, double kpx, String path, String flags) {
    }

    // Called by the render hooks of jfx-static-feature, which find them by name
    private static void enter(NGNode node) {
        RenderCountCollector.enter(node);
    }

    private static void exit() {
        RenderCountCollector.exit();
    }

    private static void mask(boolean stroke, boolean dashed, int w, int h) {
        RenderCountCollector.recordMask(stroke, dashed, w, h);
    }

    private static void offscreen(int w, int h) {
        RenderCountCollector.recordOffscreen(w, h);
    }

    private static void nodeOffscreen(int w, int h) {
        RenderCountCollector.recordNodeOffscreen(w, h);
    }

    private static void cacheRebuild(NGNode node, boolean full, int w, int h) {
        RenderCountCollector.cacheRebuild(node, full, w, h);
    }

    private static void collectPeers(Node node, Map<NGNode, Node> nodes) {
        nodes.put(NodeHelper.getPeer(node), node);
        if (node.getClip() != null) {
            collectPeers(node.getClip(), nodes);
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collectPeers(child, nodes);
            }
        }
    }

    // The node up to its nearest styled ancestor, plus three levels above that
    private static String describePath(Node node) {
        var segments = new ArrayList<String>();
        int above = -1;
        for (Node at = node; at != null && above < 3; at = at.getParent()) {
            segments.add(describeSegment(at));
            if (above >= 0 || at.getId() != null || !at.getStyleClass().isEmpty()) {
                above++;
            }
        }
        var path = new StringJoiner(" > ");
        for (int i = segments.size() - 1; i >= 0; i--) {
            path.add(segments.get(i));
        }
        return path.toString();
    }

    private static String describeSegment(Node node) {
        Class<?> type = node.getClass();
        while (type.getSimpleName().isEmpty()) {
            type = type.getSuperclass();
        }
        var segment = new StringBuilder(type.getSimpleName());
        if (node.getId() != null) {
            segment.append('#').append(node.getId());
        }
        for (String styleClass : node.getStyleClass()) {
            segment.append('.').append(styleClass);
        }
        return segment.toString();
    }

    private static String describeFlags(Node node) {
        var flags = new StringJoiner(" ");
        if (node.getOpacity() < 1) {
            flags.add(String.format(Locale.ROOT, "opacity=%.2f", node.getOpacity()));
        }
        if (node.getClip() != null) {
            flags.add("clip=" + node.getClip().getClass().getSimpleName());
        }
        if (node.getEffect() != null) {
            flags.add("effect=" + node.getEffect().getClass().getSimpleName());
        }
        if (node.isCache()) {
            flags.add("cache");
        }
        if (node.getBlendMode() != null) {
            flags.add("blend=" + node.getBlendMode());
        }
        if (node instanceof Region region && region.getBackground() != null) {
            for (BackgroundFill fill : region.getBackground().getFills()) {
                int stops = getStopCount(fill.getFill());
                if (stops > 12) {
                    flags.add("gradient=" + stops);
                }
            }
        }
        return flags.length() == 0 ? "-" : flags.toString();
    }

    private static int getStopCount(Paint paint) {
        if (paint instanceof LinearGradient linear) {
            return linear.getStops().size();
        } else if (paint instanceof RadialGradient radial) {
            return radial.getStops().size();
        }
        return 0;
    }

    private RenderCounters() {
    }

    private static final Kind[] KINDS = Kind.values();

}
