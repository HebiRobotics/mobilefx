/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host.internal.diagnostics;

import com.sun.javafx.sg.prism.NGNode;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Prism slow paths per peer, recorded on the render thread by {@link RenderCountersHooks} and taken by the
 * public RenderCounters report. Events are charged to the innermost node that is rendering. A root pass is one
 * render of a tree from outside any node, i.e., once per dirty region, overlay or snapshot, so it is not a frame.
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
public final class RenderCounts {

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

    /** Count and area per kind at 2 * ordinal and 2 * ordinal + 1, keyed by peer or null outside any node */
    public record Taken(Map<NGNode, long[]> counts, int rootPasses, long zeroArea) {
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

    public static void mask(boolean stroke, boolean dashed, int w, int h) {
        add(current(), dashed ? Kind.MASK_DASHED : stroke ? Kind.MASK_STROKE : Kind.MASK_FILL, w, h);
    }

    public static void nodeOffscreen(int w, int h) {
        add(current(), Kind.NODE_OFFSCREEN, w, h);
    }

    public static void offscreen(int w, int h) {
        add(current(), Kind.OFFSCREEN, w, h);
    }

    public static void cacheRebuild(NGNode node, boolean full, int w, int h) {
        add(node, full ? Kind.CACHE_FULL : Kind.CACHE_STRIP, w, h);
    }

    /** Takes and clears the counts */
    public static Taken take() {
        synchronized (LOCK) {
            var taken = new Taken(counts, rootPasses, zeroArea);
            counts = new IdentityHashMap<>();
            rootPasses = 0;
            zeroArea = 0;
            return taken;
        }
    }

    private static NGNode current() {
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

    private RenderCounts() {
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
