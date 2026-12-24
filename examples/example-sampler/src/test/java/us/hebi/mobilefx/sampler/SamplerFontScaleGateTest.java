package us.hebi.mobilefx.sampler;

import javafx.application.ColorScheme;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextInputControl;
import javafx.scene.text.Text;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.Avatar;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks that all text grows at the font scale 2.0, except for the roles that iOS keeps at a fixed size. The tested
 * pages have the tab bar, segments, wheels, and the calendar.
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
public class SamplerFontScaleGateTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.ensureStarted();
        frozen = FxTestToolkit.freezeMotion();
        host = FxTestToolkit.runAndWait(FakeHost::install);
    }

    @AfterAll
    public static void reset() throws Exception {
        frozen.close();
        FxTestToolkit.runAndWait(() -> {
            host.setFontScale(1);
            host.close();
        });
        FxTestToolkit.resetTheme();
    }

    @FxTest
    public void onlyFixedRolesKeepTheirSizeOnIos() throws Exception {
        // the roles that FontScaleTables.computeIosSize keeps at their size
        checkUnscaled(MobileOs.IOS, EnumSet.of(TextRole.TAB, TextRole.COUNT, TextRole.WHEEL, TextRole.DAY,
                TextRole.WEEKDAY, TextRole.TIME, TextRole.TIME_INPUT, TextRole.SEGMENT));
    }

    @FxTest
    public void allTextScalesOnAndroid() throws Exception {
        checkUnscaled(MobileOs.ANDROID, EnumSet.noneOf(TextRole.class));
    }

    private static void checkUnscaled(MobileOs platform, Set<TextRole> fixed) throws Exception {
        FxTestToolkit.useTheme(platform, ColorScheme.LIGHT);
        var base = new LinkedHashMap<String, Double>();
        var scaled = new LinkedHashMap<String, Double>();
        var roles = new LinkedHashMap<String, TextRole>();
        for (double scale : new double[]{1.0, 2.0}) {
            FxTestToolkit.runAndWait(() -> host.setFontScale(scale));
            for (var page : Samples.getAll()) {
                if (PAGES.contains(page.getName())) {
                    var content = FxTestToolkit.runAndWait(page::createContent);
                    var root = SamplerFontScaleTest.show(page, content);
                    var sizes = scale == 1.0 ? base : scaled;
                    FxTestToolkit.runAndWait(() -> walk(page.getName() + " | ", root, sizes, roles));
                    if (page.isDemo()) {
                        var demo = FxTestToolkit.runAndWait(() -> page.openDemo(content));
                        FxTestToolkit.waitForEvents();
                        FxTestToolkit.runAndWait(() -> walk(page.getName() + " - demo | ", demo, sizes, roles));
                    }
                }
            }
        }
        var offenders = new ArrayList<String>();
        var seen = EnumSet.noneOf(TextRole.class);
        scaled.forEach((key, size) -> {
            TextRole role = roles.get(key);
            if (role != null && ON_PAGES.contains(role)) {
                seen.add(role);
            }
            if (size.equals(base.get(key)) && !fixed.contains(role)) {
                offenders.add(key.substring(0, key.lastIndexOf('#')) + " (" + size + "px)");
            }
        });
        assertEquals(ON_PAGES, seen, "roles on the pages");
        assertEquals(List.of(), offenders, "text that does not scale");
    }

    private static void walk(String page, Node node, Map<String, Double> sizes, Map<String, TextRole> roles) {
        // the initials of an avatar keep their size as the monogram (_avatar.scss)
        if (!node.isVisible() || node instanceof TextInputControl || node instanceof Avatar) {
            return;
        }
        if (node instanceof Text text && text.getText() != null && !text.getText().isEmpty()) {
            String identity = page + SamplerFontScaleTest.identity(text);
            int occurrence = 0;
            while (sizes.containsKey(identity + "#" + occurrence)) {
                occurrence++;
            }
            sizes.put(identity + "#" + occurrence, text.getFont().getSize());
            roles.put(identity + "#" + occurrence, role(text));
        }
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> walk(page, child, sizes, roles));
        }
    }

    // the role on the text itself or else on its nearest Labeled
    private static TextRole role(Text text) {
        Node labeled = text.getParent();
        while (labeled != null && !(labeled instanceof Labeled)) {
            labeled = labeled.getParent();
        }
        for (Node holder : labeled == null ? List.<Node>of(text) : List.of(text, labeled)) {
            for (TextRole role : TextRole.values()) {
                if (holder.getStyleClass().contains(role.getStyleClass())) {
                    return role;
                }
            }
        }
        return null;
    }

    private static FxTestToolkit.FrozenMotion frozen;
    private static FakeHost host;
    private static final Set<String> PAGES = Set.of("Adaptive Navigation", "Selection", "Date and time");
    private static final Set<TextRole> ON_PAGES = EnumSet.of(TextRole.TAB, TextRole.COUNT, TextRole.WHEEL,
            TextRole.DAY, TextRole.WEEKDAY, TextRole.SEGMENT);

}
