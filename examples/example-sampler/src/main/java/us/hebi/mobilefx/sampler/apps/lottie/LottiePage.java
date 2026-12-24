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
import us.hebi.mobilefx.sampler.Samples;

import java.util.List;

/**
 * Lottie animations that the {@link LottiePlayer} of lottie4j draws on a Canvas. A pager shows the scenes, and the
 * selected scene plays in a loop. The marks for success and error play once when they are touched. Everything fits on
 * one screen.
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
            player.seekToFrame(getLastFrame(player));
            var page = new StackPane(player);
            page.setAccessibleText(CAPTIONS.get(i));
            pager.getPages().add(page);
        }
        pager.selectedIndexProperty().addListener((obs, old, index) -> onSceneChanged(old.intValue(), index.intValue()));
        caption.setText(CAPTIONS.get(0));
        caption.setWrapText(true);
        caption.setTextAlignment(TextAlignment.CENTER);
        caption.setAlignment(Pos.CENTER);
        caption.setMaxWidth(Double.MAX_VALUE);
        VBox.setMargin(caption, new Insets(8, 16, 4, 16));
        VBox.setVgrow(sceneStage, Priority.ALWAYS);

        var markRow = new HBox(MARK_SPACING, createMark(marks.get(0), "Success"), createMark(marks.get(1), "Error"));
        markRow.setAlignment(Pos.CENTER);
        markRow.setPadding(new Insets(8, 16, 8, 16));
        var hint = TextRole.FOOTNOTE.createLabel("Touch a mark to play");
        hint.getStyleClass().add(Styles.TEXT_MUTED);
        hint.setMaxWidth(Double.MAX_VALUE);
        hint.setAlignment(Pos.CENTER);
        VBox.setMargin(hint, new Insets(0, 16, 16, 16));

        var dots = new StackPane(new PageIndicator(pager));
        var scenesPart = new VBox(new ListSection("Scenes"), sceneStage, caption, dots);
        var marksPart = new VBox(new ListSection("Marks"), markRow, hint);
        marksPart.setAlignment(Pos.CENTER_LEFT);
        // in landscape the marks go beside the scenes, because there is too little height below them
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

        // also stops when the window closes, because the animation timer would keep running
        showing = content.sceneProperty().flatMap(Scene::windowProperty).flatMap(Window::showingProperty).orElse(false);
        showing.addListener(obs -> {
            if (showing.getValue()) {
                startIfNeeded();
            } else {
                stop();
            }
        });
    }

    // A page in another tab or below a pushed page stays in the scene. Checking only the window would therefore keep it
    // drawing.
    @Override
    public void onShow() {
        shown = true;
        startIfNeeded();
    }

    @Override
    public void onHide() {
        shown = false;
        stop();
    }

    private void onSceneChanged(int old, int index) {
        var previous = scenes.get(old);
        previous.stop();
        previous.seekToFrame(getLastFrame(previous));
        caption.setText(CAPTIONS.get(index));
        if (shown && showing.getValue()) {
            startIfNeeded();
        } else {
            stop();
        }
    }

    private void startIfNeeded() {
        var current = scenes.get(pager.getSelectedIndex());
        if (shown && showing.getValue() && !current.isPlaying()) {
            playInLoop(current);
        }
    }

    private void stop() {
        scenes.forEach(LottiePlayer::stop);
        for (var mark : marks) {
            if (mark.isPlaying()) {
                mark.stop();
                mark.seekToFrame(getLastFrame(mark));
            }
        }
    }

    // plays on the press, since a tap fires on the release
    private static StackPane createMark(LottiePlayer player, String name) {
        player.setBackgroundColor(Color.TRANSPARENT);
        player.seekToFrame(getLastFrame(player));
        var target = new StackPane(player);
        target.setAccessibleText(name);
        target.setOnMousePressed(event -> play(player));
        return target;
    }

    private static void play(LottiePlayer player) {
        if (MobileTheme.getAnimations() == Animations.OFF) {
            player.stop();
            player.seekToFrame(getLastFrame(player));
            return;
        }
        player.playOnceFromStart();
    }

    private static void playInLoop(LottiePlayer player) {
        player.stop();
        if (MobileTheme.getAnimations() == Animations.OFF) {
            player.seekToFrame(getLastFrame(player));
        } else {
            player.seekToFrame(0);
            player.play();
        }
    }

    // the scenes end where they start, so the last frame shows the whole picture
    private static int getLastFrame(LottiePlayer player) {
        return FrameTiming.getLastRenderableFrame(player.getAnimation());
    }

    private static LottiePlayer loadPlayer(String resource, int size) {
        try {
            var animation = LottieFileLoader.loadJson(Samples.readText(LottiePage.class, resource));
            return new LottiePlayer(animation, size, size);
        } catch (LottieFileException e) {
            throw new IllegalStateException(resource, e);
        }
    }

    // A square viewport keeps the clip of lottie4j on whole pixels at any whole size. Otherwise, each Canvas operation
    // goes through a temporary buffer (jfx NGCanvas.java:687). The outer 35 columns of the cloud are empty, so they can
    // be cropped.
    private static LottiePlayer cropSides(LottiePlayer player, int sideCrop) {
        player.crop(0, sideCrop, 0, sideCrop);
        return player;
    }

    private static final int MARK_SIZE = 120;
    private static final int MARK_SPACING = 24;
    // about the size of a mark
    private static final int MIN_SCENE_SIZE = 140;
    // the S20 draws every scene at the full 120 Hz up to this size, but only at about 77 fps at full width
    private static final int MAX_SCENE_SIZE = 200;
    private static final int SCENE_MARGIN = 16;
    private static final List<String> CAPTIONS = List.of(
            "Cloud Robotics Abstract by Abdul Latif",
            "Earth Hour by Amanda",
            "Space Boy Developer by yogesh nandal");

    private final List<LottiePlayer> scenes = List.of(
            cropSides(loadPlayer("cloud-robotics-abstract.json", MIN_SCENE_SIZE), 35),
            loadPlayer("earth-hour.json", MIN_SCENE_SIZE),
            loadPlayer("space-boy-developer.json", MIN_SCENE_SIZE));
    private final Pager pager = new Pager();
    // sizes the scenes before the pager lays them out, because the pager only asks its pages for the pref height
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
    private final Label caption = TextRole.SUBHEADLINE.createLabel(null);
    private final List<LottiePlayer> marks = List.of(loadPlayer("success.json", MARK_SIZE), loadPlayer("error.json", MARK_SIZE));
    private final ObservableValue<Boolean> showing;
    private boolean shown;

}
