package us.hebi.mobilefx.sampler.apps.lottie;

import com.lottie4j.core.exception.LottieFileException;
import com.lottie4j.core.file.LottieFileLoader;
import com.lottie4j.fxplayer.LottiePlayer;
import com.lottie4j.fxplayer.util.FrameTiming;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;
import javafx.stage.Window;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.PageIndicator;
import us.hebi.mobilefx.controls.Pager;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.sampler.SamplerPages;

import java.util.List;

/**
 * Lottie animations drawn on a Canvas by lottie4j's {@link LottiePlayer}. The shown scene of a pager loops, and a
 * success and an error mark play once when touched. Everything fits on one screen.
 *
 * @author Florian Enner
 * @since 08 Dec 2026
 */
@Reachable(resources = "*.json")
@Reachable(condition = com.lottie4j.core.file.LottieFileLoader.class, memberAccess = {MemberAccess.ALL_DECLARED_FIELDS, MemberAccess.ALL_DECLARED_METHODS}, classes = {
        com.lottie4j.core.definition.AnimatedValueType.class,
        com.lottie4j.core.definition.BlendMode.class,
        com.lottie4j.core.definition.Composite.class,
        com.lottie4j.core.definition.EffectType.class,
        com.lottie4j.core.definition.FillRule.class,
        com.lottie4j.core.definition.GradientType.class,
        com.lottie4j.core.definition.LayerType.class,
        com.lottie4j.core.definition.LineCap.class,
        com.lottie4j.core.definition.LineJoin.class,
        com.lottie4j.core.definition.MatteMode.class,
        com.lottie4j.core.definition.MergeMode.class,
        com.lottie4j.core.definition.ShapeGroup.class,
        com.lottie4j.core.definition.ShapeType.class,
        com.lottie4j.core.definition.StarType.class,
        com.lottie4j.core.definition.StrokeDashType.class,
        com.lottie4j.core.definition.TrimMultipleShapes.class
})
@Reachable(condition = com.lottie4j.core.file.LottieFileLoader.class, memberAccess = {MemberAccess.ALL_DECLARED_CONSTRUCTORS, MemberAccess.ALL_DECLARED_METHODS}, classes = {
        com.lottie4j.core.model.animation.Animated.class,
        com.lottie4j.core.model.animation.AnimatedPosition.class,
        com.lottie4j.core.model.animation.Animation.class,
        com.lottie4j.core.model.animation.EasingHandle.class,
        com.lottie4j.core.model.animation.Marker.class,
        com.lottie4j.core.model.asset.Asset.class,
        com.lottie4j.core.model.bezier.AnimatedBezier.class,
        com.lottie4j.core.model.bezier.BezierDefinition.class,
        com.lottie4j.core.model.bezier.BezierKeyframe.class,
        com.lottie4j.core.model.bezier.FixedBezier.class,
        com.lottie4j.core.model.effect.Effect.class,
        com.lottie4j.core.model.effect.EffectValue.class,
        com.lottie4j.core.model.keyframe.NumberKeyframe.class,
        com.lottie4j.core.model.keyframe.TimedKeyframe.class,
        com.lottie4j.core.model.layer.AudioSettings.class,
        com.lottie4j.core.model.layer.Layer.class,
        com.lottie4j.core.model.layer.Mask.class,
        com.lottie4j.core.model.shape.UnknownShape.class,
        com.lottie4j.core.model.shape.grouping.Group.class,
        com.lottie4j.core.model.shape.grouping.Transform.class,
        com.lottie4j.core.model.shape.modifier.Merge.class,
        com.lottie4j.core.model.shape.modifier.OffsetPath.class,
        com.lottie4j.core.model.shape.modifier.Pucker.class,
        com.lottie4j.core.model.shape.modifier.Repeater.class,
        com.lottie4j.core.model.shape.modifier.RoundedCorners.class,
        com.lottie4j.core.model.shape.modifier.TrimPath.class,
        com.lottie4j.core.model.shape.modifier.Twist.class,
        com.lottie4j.core.model.shape.modifier.ZigZag.class,
        com.lottie4j.core.model.shape.shape.Ellipse.class,
        com.lottie4j.core.model.shape.shape.Path.class,
        com.lottie4j.core.model.shape.shape.Polystar.class,
        com.lottie4j.core.model.shape.shape.Rectangle.class,
        com.lottie4j.core.model.shape.style.Fill.class,
        com.lottie4j.core.model.shape.style.GradientFill.class,
        com.lottie4j.core.model.shape.style.GradientFill.GradientColor.class,
        com.lottie4j.core.model.shape.style.GradientStroke.class,
        com.lottie4j.core.model.shape.style.GradientStroke.GradientColor.class,
        com.lottie4j.core.model.shape.style.NoStyle.class,
        com.lottie4j.core.model.shape.style.Stroke.class,
        com.lottie4j.core.model.text.Font.class,
        com.lottie4j.core.model.text.FontList.class,
        com.lottie4j.core.model.text.TextData.class,
        com.lottie4j.core.model.text.TextDocument.class,
        com.lottie4j.core.model.text.TextKeyframe.class,
        com.lottie4j.core.model.transform.Position.class,
        com.lottie4j.core.model.transform.RepeaterTransform.class,
        com.lottie4j.core.model.transform.StrokeDash.class,
        com.lottie4j.core.model.transform.Transform.class
})
@Reachable(condition = com.lottie4j.core.file.LottieFileLoader.class, memberAccess = MemberAccess.ALL_DECLARED_CONSTRUCTORS, classes = {
        com.lottie4j.core.helper.BezierDeserializer.class,
        com.lottie4j.core.helper.KeyframeDeserializer.class,
        com.lottie4j.core.model.shape.ShapeTypeIdResolver.class
})
public final class LottiePage extends Page {

    public LottiePage() {
        super("Lottie Animations");

        for (int i = 0; i < scenes.size(); i++) {
            var player = scenes.get(i);
            player.setBackgroundColor(Color.TRANSPARENT);
            player.seekToFrame(lastFrame(player));
            var page = new StackPane(player);
            page.setAccessibleText(CAPTIONS.get(i));
            pager.getPages().add(page);
        }
        pager.selectedIndexProperty().addListener((obs, old, index) -> {
            var previous = scenes.get(old.intValue());
            previous.stop();
            previous.seekToFrame(lastFrame(previous));
            caption.setText(CAPTIONS.get(index.intValue()));
            update();
        });
        caption.setText(CAPTIONS.get(0));
        caption.setWrapText(true);
        caption.setTextAlignment(TextAlignment.CENTER);
        caption.setAlignment(Pos.CENTER);
        caption.setMaxWidth(Double.MAX_VALUE);
        VBox.setMargin(caption, new Insets(8, 16, 4, 16));
        VBox.setVgrow(sceneStage, Priority.ALWAYS);

        var markRow = new HBox(MARK_SPACING, mark(marks.get(0), "Success"), mark(marks.get(1), "Error"));
        markRow.setAlignment(Pos.CENTER);
        markRow.setPadding(new Insets(8, 16, 8, 16));
        var hint = TextRole.FOOTNOTE.label("Touch a mark to play");
        hint.getStyleClass().add(Styles.TEXT_MUTED);
        hint.setMaxWidth(Double.MAX_VALUE);
        hint.setAlignment(Pos.CENTER);
        VBox.setMargin(hint, new Insets(0, 16, 16, 16));

        var dots = new StackPane(new PageIndicator(pager));
        var scenesPart = new VBox(new ListSection("Scenes"), sceneStage, caption, dots);
        var marksPart = new VBox(new ListSection("Marks"), markRow, hint);
        marksPart.setAlignment(Pos.CENTER_LEFT);
        // in landscape the marks go beside the scenes, as there is too little height below them
        var content = new Pane(scenesPart, marksPart) {
            @Override
            protected void layoutChildren() {
                double width = getWidth();
                double height = getHeight();
                if (width > height) {
                    double marksWidth = Math.min(width / 2, marksPart.prefWidth(-1));
                    scenesPart.resizeRelocate(0, 0, width - marksWidth, height);
                    marksPart.resizeRelocate(width - marksWidth, 0, marksWidth, height);
                } else {
                    double marksHeight = Math.min(height / 2, marksPart.prefHeight(width));
                    scenesPart.resizeRelocate(0, 0, width, height - marksHeight);
                    marksPart.resizeRelocate(0, height - marksHeight, width, marksHeight);
                }
            }
        };
        content.getStyleClass().add(Styles.GROUPED);
        setContent(content);

        // also stops on a closed window, which would keep the animation timer running
        showing = content.sceneProperty().flatMap(Scene::windowProperty).flatMap(Window::showingProperty).orElse(false);
        showing.addListener(obs -> update());
    }

    // a page under a pushed page or another tab stays in the scene, so the window alone would keep it drawing
    @Override
    public void onShow() {
        shown = true;
        update();
    }

    @Override
    public void onHide() {
        shown = false;
        update();
    }

    private void update() {
        var current = scenes.get(pager.getSelectedIndex());
        if (shown && showing.getValue()) {
            if (!current.isPlaying()) {
                loop(current);
            }
        } else {
            scenes.forEach(LottiePlayer::stop);
            for (var mark : marks) {
                if (mark.isPlaying()) {
                    mark.stop();
                    mark.seekToFrame(lastFrame(mark));
                }
            }
        }
    }

    // plays on the press, since a tap fires on the release
    private static StackPane mark(LottiePlayer player, String name) {
        player.setBackgroundColor(Color.TRANSPARENT);
        player.seekToFrame(lastFrame(player));
        var target = new StackPane(player);
        target.setAccessibleText(name);
        target.setOnMousePressed(event -> play(player));
        return target;
    }

    private static void play(LottiePlayer player) {
        if (MobileTheme.getAnimations() == Animations.OFF) {
            player.stop();
            player.seekToFrame(lastFrame(player));
            return;
        }
        player.playOnceFromStart();
    }

    private static void loop(LottiePlayer player) {
        player.stop();
        if (MobileTheme.getAnimations() == Animations.OFF) {
            player.seekToFrame(lastFrame(player));
        } else {
            player.seekToFrame(0);
            player.play();
        }
    }

    // the scenes' loops end where they start, so the last frame shows the whole picture
    private static int lastFrame(LottiePlayer player) {
        return FrameTiming.getLastRenderableFrame(player.getAnimation());
    }

    private static LottiePlayer player(String resource, int size) {
        try {
            var animation = LottieFileLoader.loadJson(SamplerPages.readText(LottiePage.class, resource));
            return new LottiePlayer(animation, size, size);
        } catch (LottieFileException e) {
            throw new IllegalStateException(resource, e);
        }
    }

    // a square viewport keeps lottie4j's clip on whole pixels at any whole size, else each Canvas op goes through a
    // temporary buffer (jfx NGCanvas.java:687); the cloud's art leaves its outer 35 columns empty
    private static LottiePlayer square(LottiePlayer player, int sideCrop) {
        player.crop(0, sideCrop, 0, sideCrop);
        return player;
    }

    private static final int MARK_SIZE = 120;
    private static final int MARK_SPACING = 24;
    // about a mark's size
    private static final int MIN_SCENE_SIZE = 140;
    // the S20 draws every scene at its full 120 Hz up to this size, and at about 77 fps at full width
    private static final int MAX_SCENE_SIZE = 200;
    private static final int SCENE_MARGIN = 16;
    private static final List<String> CAPTIONS = List.of(
            "Cloud Robotics Abstract by Abdul Latif",
            "Earth Hour by Amanda",
            "Space Boy Developer by yogesh nandal");

    private final List<LottiePlayer> scenes = List.of(
            square(player("cloud-robotics-abstract.json", MIN_SCENE_SIZE), 35),
            player("earth-hour.json", MIN_SCENE_SIZE),
            player("space-boy-developer.json", MIN_SCENE_SIZE));
    private final Pager pager = new Pager();
    // sizes the scenes before the pager lays them out, as the pager only asks its pages for their pref height
    private final StackPane sceneStage = new StackPane(pager) {
        @Override
        protected double computeMinHeight(double width) {
            return MIN_SCENE_SIZE;
        }

        @Override
        protected double computePrefHeight(double width) {
            return MIN_SCENE_SIZE;
        }

        @Override
        protected void layoutChildren() {
            int size = (int) Math.max(MIN_SCENE_SIZE, Math.min(MAX_SCENE_SIZE, Math.min(getWidth() - 2 * SCENE_MARGIN, getHeight())));
            scenes.forEach(player -> player.resizeRender(size, size));
            super.layoutChildren();
        }
    };
    private final Label caption = TextRole.SUBHEADLINE.label(null);
    private final List<LottiePlayer> marks = List.of(player("success.json", MARK_SIZE), player("error.json", MARK_SIZE));
    private final ObservableValue<Boolean> showing;
    private boolean shown;

}
