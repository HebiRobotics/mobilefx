package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableProperty;
import javafx.scene.Scene;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SkinBase;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The -mobile-* properties of a skin from a stylesheet, and the motion of the base class. The skin comes from setSkin
 * or from -fx-skin. Control.getCssMetaData includes the properties of the skin.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class MotionSkinTest {

    @FxTest
    public void skinPropertyFromStylesheet() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var label = new Label("x");
            var skin = new LengthSkin(label);
            label.setSkin(skin);
            var scene = new Scene(new StackPane(label));
            scene.getStylesheets().add(stylesheet(".label { -mobile-test-length: 42px; }"));
            label.applyCss();
            assertTrue(label.getCssMetaData().contains(LengthSkin.LENGTH), "the control lists the skin's property");
            assertEquals(42, skin.length.get());
        });
    }

    // JavaFX sets a styleable property to null for "none", so the motion falls back to the default
    @FxTest
    public void motionNoneIsTheDefault() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var label = new Label("x");
            var skin = new LengthSkin(label);
            label.setSkin(skin);
            var root = new StackPane(label);
            var scene = new Scene(root);
            scene.getStylesheets().add(stylesheet(".root { -mobile-motion: android; } .label { -mobile-motion: none; }"));
            root.applyCss();
            assertEquals(Motion.Style.IOS, skin.getMotion(), "the system's on the desktop");
        });
    }

    @FxTest
    public void skinPropertyWithSkinFromCss() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var label = new Label("x");
            var scene = new Scene(new StackPane(label));
            scene.getStylesheets().add(stylesheet(".label { -fx-skin: \"" + LengthSkin.class.getName() + "\"; -mobile-test-length: 42px; }"));
            // the first CSS pass creates the skin and reapplies the CSS, so the property of the skin is only set in the
            // next pass
            label.applyCss();
            var skin = assertInstanceOf(LengthSkin.class, label.getSkin());
            assertTrue(label.getCssMetaData().contains(LengthSkin.LENGTH));
            assertEquals(0, skin.length.get(), "the skin's default in the first pass");
            label.applyCss();
            assertEquals(42, skin.length.get());
        });
    }

    @FxTest
    public void motionInheritedFromTheRoot() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var label = new Label("x");
            var skin = new LengthSkin(label);
            label.setSkin(skin);
            var root = new StackPane(new StackPane(label));
            var scene = new Scene(root);
            assertEquals(Motion.Style.IOS, skin.getMotion(), "the system's on the desktop");
            scene.getStylesheets().add(stylesheet(".root { -mobile-motion: android; }"));
            root.applyCss();
            assertEquals(Motion.Style.ANDROID, skin.getMotion());
        });
    }

    @FxTest
    public void themesSetTheMotion() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var toggle = new Switch();
                var shell = new Shell();
                shell.getChildren().add(toggle);
                var scene = new Scene(new MobileRoot(shell));
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                shell.applyCss();
                shell.applyCss();
                var expected = platform.isAndroid() ? Motion.Style.ANDROID : Motion.Style.IOS;
                assertEquals(expected, ((SwitchSkin) toggle.getSkin()).getMotion(), platform.name());
                assertEquals(expected, getMotionStyle(shell), platform.name());
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static Motion.Style getMotionStyle(Shell shell) {
        var metaData = shell.getCssMetaData().stream().filter(data -> data.getProperty().equals("-mobile-motion")).findFirst().orElseThrow();
        return ((CssMetaData<Shell, Motion.Style>) metaData).getStyleableProperty(shell).getValue();
    }

    @FxTest
    public void valueJumpsWithReducedMotion() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var label = new Label("x");
            var skin = new LengthSkin(label);
            label.setSkin(skin);
            new Scene(new StackPane(label)).getPreferences().setReducedMotion(true);
            skin.offset.animateTo(20);
            assertFalse(skin.offset.isRunning());
            assertEquals(20, skin.part.getTranslateX());
        });
    }

    @FxTest
    public void disposeStopsTheMotion() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var label = new Label("x");
            var skin = new LengthSkin(label);
            label.setSkin(skin);
            var scene = new Scene(new StackPane(label));
            scene.getPreferences().setReducedMotion(false);
            assertTrue(Motion.isAnimated(label));

            skin.offset.animateTo(20);
            assertTrue(skin.offset.isRunning());
            label.setSkin(null);
            assertFalse(skin.offset.isRunning(), "stopped with the skin");
        });
    }

    // e.g. a switch that slid with the Android curve and is then tapped in the iOS theme
    @FxTest
    public void springStartsWhereTheCurveLeftTheValue() throws Exception {
        FxTestToolkit.ensureStarted();
        var skin = FxTestToolkit.runAndWait(() -> {
            var label = new Label("x");
            var created = new LengthSkin(label);
            label.setSkin(created);
            var root = new StackPane(label);
            var scene = new Scene(root);
            scene.getPreferences().setReducedMotion(false);
            scene.getStylesheets().add(stylesheet(".root { -mobile-motion: android; }"));
            root.applyCss();
            created.offset.animateTo(20);
            assertTrue(created.offset.isRunning(), "the curve");
            return created;
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !skin.offset.isRunning()));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(20, skin.part.getTranslateX());
            var root = skin.getSkinnable().getParent();
            root.getScene().getStylesheets().setAll(stylesheet(".root { -mobile-motion: ios; }"));
            root.applyCss();
            assertEquals(Motion.Style.IOS, skin.getMotion());
            skin.offset.animateTo(0);
            assertTrue(skin.offset.isRunning(), "springs back");
            assertEquals(20, skin.part.getTranslateX(), "from where it was");
            skin.getSkinnable().setSkin(null);
        });
    }

    // The Material springs by -mobile-motion-scheme. A spatial value only overshoots with the expressive scheme, and
    // not under reduced motion. An effects value never does. The Views scheme uses the curve of the value, which is
    // none here.
    @FxTest
    public void androidSchemesPickTheSprings() throws Exception {
        FxTestToolkit.ensureStarted();
        for (var scheme : MobileTheme.AndroidMotion.values()) {
            for (boolean reduced : new boolean[]{false, true}) {
                String what = scheme + (reduced ? " reduced" : "");
                double[] farthest = {0, 0};
                var skin = FxTestToolkit.runAndWait(() -> {
                    var label = new Label("x");
                    var created = new SchemeSkin(label, farthest);
                    label.setSkin(created);
                    var root = new StackPane(new StackPane(label));
                    var scene = new Scene(root);
                    MotionScenes.setAnimations(scene, reduced ? MobileTheme.Animations.REDUCED : MobileTheme.Animations.FULL);
                    scene.getStylesheets().add(stylesheet(".root { -mobile-motion: android; -mobile-motion-scheme: "
                            + scheme.name().toLowerCase() + "; }"));
                    root.applyCss();
                    assertEquals(scheme, created.getMotionScheme(), what + " inherited from the root");
                    created.spatial.animateTo(20);
                    created.effects.animateTo(20);
                    assertEquals(scheme != MobileTheme.AndroidMotion.VIEWS, created.spatial.isRunning(), what);
                    assertEquals(scheme != MobileTheme.AndroidMotion.VIEWS, created.effects.isRunning(), what);
                    return created;
                });
                FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !skin.spatial.isRunning() && !skin.effects.isRunning()));
                FxTestToolkit.runAndWait(() -> {
                    assertEquals(20, skin.spatial.get(), what);
                    assertEquals(20, skin.effects.get(), what);
                    assertEquals(scheme == MobileTheme.AndroidMotion.EXPRESSIVE && !reduced, farthest[0] > 20.5, what + " spatial " + farthest[0]);
                    assertTrue(farthest[1] <= 20, what + " effects " + farthest[1]);
                    skin.getSkinnable().setSkin(null);
                });
            }
        }
    }

    // a stylesheet change resets the properties of the old skin through the metadata of that skin
    @FxTest
    public void otherSkinSurvivesAStylesheetChange() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            List<Control> controls = List.of(new ComboBox<>(), new MenuButton("Menu"), new ChoiceBox<>(), new TabPane(new Tab("Tab")),
                    new Spinner<Integer>(0, 9, 1), new ScrollPane(), new Carousel(), new CalendarView(), new RangeSlider(), new WheelPicker<>(),
                    new TextField(), new TextArea());
            var root = new VBox();
            root.getChildren().addAll(controls);
            var scene = new Scene(root);
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                root.applyCss();
                root.applyCss();
                for (Control control : controls) {
                    control.setSkin(new SkinBase<>(control) {
                    });
                }
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform.isIos() ? MobileOs.ANDROID : MobileOs.IOS));
                assertDoesNotThrow(root::applyCss, platform.name());
                controls.forEach(control -> control.setSkin(null));
                scene.setUserAgentStylesheet(null);
                root.applyCss();
            }
        });
    }

    private static String stylesheet(String css) {
        return "data:text/css;base64," + Base64.getEncoder().encodeToString(css.getBytes(StandardCharsets.UTF_8));
    }

    // one value for each kind of Material spring, without a curve for the Views scheme
    private static class SchemeSkin extends MotionSkin<Label> {

        SchemeSkin(Label label, double[] farthest) {
            super(label);
            spatial = createAnimatedValue(Motion.SWITCH, Duration.ZERO, Motion.STANDARD, Motion.Token.FAST_SPATIAL, 0.05,
                    value -> farthest[0] = Math.max(farthest[0], value));
            effects = createAnimatedValue(Motion.SWITCH, Duration.ZERO, Motion.STANDARD, Motion.Token.FAST_EFFECTS, 0.05,
                    value -> farthest[1] = Math.max(farthest[1], value));
        }

        final AnimatedValue spatial;
        final AnimatedValue effects;

    }

    /**
     * Created by CSS in skinPropertyWithSkinFromCss, which needs the public class and constructor
     */
    public static class LengthSkin extends MotionSkin<Label> {

        public LengthSkin(Label label) {
            super(label);
            getChildren().add(part);
        }

        @Override
        public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
            return CSS_META_DATA;
        }

        final Region part = new Region();
        final AnimatedValue offset = createAnimatedValue(Motion.SWITCH, Motion.SWITCH_SLIDE, Motion.STANDARD, 0.05, part::setTranslateX);

        static final CssMetaData<Label, Number> LENGTH = new CssMetaData<>("-mobile-test-length", StyleConverter.getSizeConverter(), 0d) {
            @Override
            public boolean isSettable(Label label) {
                return label.getSkin() instanceof LengthSkin;
            }

            @Override
            public StyleableProperty<Number> getStyleableProperty(Label label) {
                return ((LengthSkin) label.getSkin()).length;
            }
        };
        final StyleableDoubleProperty length = new SimpleStyleableDoubleProperty(LENGTH, this, "length");

        private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

        static {
            var list = new ArrayList<>(MotionSkin.getClassCssMetaData());
            list.add(LENGTH);
            CSS_META_DATA = Collections.unmodifiableList(list);
        }

    }

}
