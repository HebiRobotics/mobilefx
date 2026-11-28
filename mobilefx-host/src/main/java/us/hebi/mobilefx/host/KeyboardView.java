/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host;

import javafx.scene.Node;
import us.hebi.mobilefx.controls.InputTraits.Capitalization;
import us.hebi.mobilefx.controls.InputTraits.Keys;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;

/**
 * The keys that DesktopKeyboard shows, which tap its type, delete and enter
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
interface KeyboardView {

    // the layout of those keys, with iOS's accessory over them, again with another while showing
    void show(Keys keys, ReturnKey returnKey, Capitalization capitalization, boolean accessory);

    void hide();

    // the node's text or caret, which the app may have changed, e.g. emptied, for the automatic shift
    void textChanged();

    // [scene px] of the keys, without the safe area below them, 0 until they have a layout, which calls resized
    double height();

    // whether the keys float at the node, which overlap nothing, as the iPad's popover pads
    boolean popover();

    // whether the node is part of the keys, e.g. a key or the scrim around a popover
    boolean holds(Node node);

}
