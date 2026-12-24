package us.hebi.mobilefx.host.internal;

import com.sun.javafx.sg.prism.NGGroup;
import com.sun.javafx.sg.prism.NGNode;
import com.sun.javafx.sg.prism.NGRectangle;
import com.sun.scenario.effect.Blend;
import javafx.scene.CacheHint;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The outer hole erases the frame only where an ancestor between the hole and the root renders into a texture, at the
 * ancestors' opacity.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public class NativeViewOuterHoleTest {

    private final NGGroup root = new NGGroup();
    private final NGGroup group = new NGGroup();
    private final NGRectangle hole = new NGRectangle();

    NativeViewOuterHoleTest() {
        root.add(-1, group);
        group.add(-1, hole);
    }

    @Test
    void nothingTexturedNeedsNoCut() {
        List<NGNode> path = new ArrayList<>();
        assertEquals(0, NativeViewOuterHole.computeOpacity(hole, root, path));
        assertEquals(List.of(hole, group), path);
    }

    @Test
    void groupOpacityCutsAtThatOpacity() {
        group.setOpacity(0.5f);
        assertEquals(0.5f, opacity());
    }

    @Test
    void cachedGroupCutsFully() {
        group.setCachedAsBitmap(true, CacheHint.DEFAULT);
        assertEquals(1, opacity());
    }

    @Test
    void onlyShapedClipsTexture() {
        NGRectangle clip = new NGRectangle();
        clip.updateRectangle(0, 0, 100, 100, 0, 0);
        group.setClipNode(clip);
        assertEquals(0, opacity());

        clip.updateRectangle(0, 0, 100, 100, 10, 10);
        assertEquals(1, opacity());
    }

    @Test
    void onlyBlendsOtherThanSrcOverTexture() {
        group.setNodeBlendMode(Blend.Mode.SRC_OVER);
        assertEquals(0, opacity());

        group.setNodeBlendMode(Blend.Mode.MULTIPLY);
        assertEquals(1, opacity());
    }

    @Test
    void invisibleHoleOrOneOutsideTheRootNeedsNoCut() {
        group.setOpacity(0.5f);
        hole.setVisible(false);
        assertEquals(0, opacity());

        hole.setVisible(true);
        assertEquals(0, NativeViewOuterHole.computeOpacity(hole, new NGGroup(), new ArrayList<>()));
    }

    private float opacity() {
        return NativeViewOuterHole.computeOpacity(hole, root, new ArrayList<>());
    }

}
