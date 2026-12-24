package us.hebi.mobilefx.host.internal.diagnostics;

import com.sun.javafx.sg.prism.NGNode;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Counts the slow paths of Prism per peer on the render thread. The render hooks of jfx-static-feature record them
 * through the public RenderCounters in images built with
 * -Dstaticfx.renderCallback=us.hebi.mobilefx.host.diagnostics.RenderCounters, and the report of RenderCounters takes
 * them.
 * <p>
 * Events are counted for the innermost node that is rendering. A root pass is one render of a tree from outside any
 * node, i.e., once per dirty region, overlay, or snapshot, so it is not a frame.
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
public final class RenderCountCollector {

    public enum Kind {
        MASK_FILL("mask-fill"),
        MASK_STROKE("mask-stroke"),
        MASK_DASHED("mask-dashed"),
        NODE_OFFSCREEN("node-offscreen"),
        OFFSCREEN("offscreen"),
        CACHE_FULL("cache-full"),
        CACHE_STRIP("cache-strip");

        Kind(String label) {
            this.label = label;
        }

        public final String label;

    }

    /** The count at 2 * ordinal of the kind and the area at 2 * ordinal + 1, keyed by peer or null outside any node */
    public record Snapshot(Map<NGNode, long[]> counts, int rootPasses, long zeroArea) {
    }

    public static void enter(NGNode node) {
        if (depth == 0) {
            synchronized (LOCK) {
                rootPasses++;
            }
        }
        if (depth == stack.length) {
            stack = Arrays.copyOf(stack, 2 * depth);
        }
        stack[depth++] = node;
    }

    public static void exit() {
        stack[--depth] = null;
    }

    public static void recordMask(boolean stroke, boolean dashed, int w, int h) {
        add(getCurrentNode(), dashed ? Kind.MASK_DASHED : stroke ? Kind.MASK_STROKE : Kind.MASK_FILL, w, h);
    }

    public static void recordNodeOffscreen(int w, int h) {
        add(getCurrentNode(), Kind.NODE_OFFSCREEN, w, h);
    }

    public static void recordOffscreen(int w, int h) {
        add(getCurrentNode(), Kind.OFFSCREEN, w, h);
    }

    public static void cacheRebuild(NGNode node, boolean full, int w, int h) {
        add(node, full ? Kind.CACHE_FULL : Kind.CACHE_STRIP, w, h);
    }

    /** Takes and clears the counts */
    public static Snapshot getAndClear() {
        synchronized (LOCK) {
            var taken = new Snapshot(counts, rootPasses, zeroArea);
            counts = new IdentityHashMap<>();
            rootPasses = 0;
            zeroArea = 0;
            return taken;
        }
    }

    private static NGNode getCurrentNode() {
        return depth == 0 ? null : stack[depth - 1];
    }

    private static void add(NGNode node, Kind kind, int w, int h) {
        synchronized (LOCK) {
            long[] values = counts.computeIfAbsent(node, key -> new long[2 * KINDS]);
            values[2 * kind.ordinal()]++;
            values[2 * kind.ordinal() + 1] += (long) Math.max(w, 0) * Math.max(h, 0);
            if (w <= 0 || h <= 0) {
                zeroArea++;
            }
        }
    }

    private RenderCountCollector() {
    }

    private static final int KINDS = Kind.values().length;

    // Render thread only
    private static NGNode[] stack = new NGNode[64];
    private static int depth = 0;

    private static final Object LOCK = new Object();
    private static Map<NGNode, long[]> counts = new IdentityHashMap<>();
    private static int rootPasses = 0;
    private static long zeroArea = 0;

}
