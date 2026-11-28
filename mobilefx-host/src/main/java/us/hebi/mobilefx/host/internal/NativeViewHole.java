/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host.internal;

import com.sun.javafx.scene.shape.RectangleHelper;
import com.sun.javafx.sg.prism.NGNode;
import com.sun.javafx.sg.prism.NGRectangle;
import com.sun.prism.CompositeMode;
import com.sun.prism.Graphics;
import javafx.scene.Node;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

/**
 * NativeViewHole: a rectangle that erases what JavaFX drew below it (DST_OUT), so a native view below the stage shows
 * through.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public final class NativeViewHole extends Rectangle {

    public NativeViewHole() {
        Helper.install(this);
        setFill(Color.BLACK);
    }

    private static final class Helper extends RectangleHelper {

        static void install(NativeViewHole hole) {
            setHelper(hole, INSTANCE);
        }

        @Override
        protected NGNode createPeerImpl(Node node) {
            return new Peer();
        }

        private static final Helper INSTANCE = new Helper();

    }

    private static final class Peer extends NGRectangle {

        @Override
        protected void renderContent(Graphics g) {
            CompositeMode previous = g.getCompositeMode();
            g.setCompositeMode(CompositeMode.DST_OUT);
            try {
                super.renderContent(g);
            } finally {
                g.setCompositeMode(previous);
            }
        }

    }

}
