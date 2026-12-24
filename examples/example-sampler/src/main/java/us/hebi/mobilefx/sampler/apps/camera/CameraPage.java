package us.hebi.mobilefx.sampler.apps.camera;

import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.camera.MobileCamera;
import us.hebi.mobile.files.MobileFiles;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobile.sensors.MobileSensors;
import us.hebi.mobile.sensors.MobileSensors.Sensor;
import us.hebi.mobilefx.camera.CameraView;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ImageRegion;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.PhotoViewer;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.sampler.AppearanceButton;
import us.hebi.mobilefx.sampler.DemoButtons;
import us.hebi.mobilefx.sampler.apps.video.VideoPage;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * The back camera of the phone in full screen, with JavaFX controls on dark surfaces above it (camera.css):
 * <ul>
 * <li>a shutter that takes photos or records videos
 * <li>a thumbnail that opens the last capture
 * <li>a rule-of-thirds grid
 * <li>a switch between fill and fit
 * <li>a level that turns with gravity. It uses the accelerometer, and within half a degree it turns yellow and plays a
 * haptic tick.
 * </ul>
 * The camera starts when the page shows and the permission is granted. The camera, a recording, and the accelerometer
 * stop when the user leaves the page. The desktop has no camera, so the page shows a placeholder there.
 */
@Reachable(resources = "camera.css")
public final class CameraPage extends Page {

    public static Shell create() {
        var shell = new Shell();
        shell.addTab("Native Camera", Icons.CAMERA, new CameraPage());
        return shell;
    }

    CameraPage() {
        super("Native Camera");
        setTabBarVisible(false);
        setContent(MobileCamera.isAvailable() ? new Region() : new EmptyState(Icons.CAMERA, "Runs on the phone",
                "The camera, video recording, and the horizon level need a phone."));

        // top bar: close and the recording time at the start, and grid, fill, appearance, and info at the end
        close.getStyleClass().addAll(SURFACE, "close-button");
        info.getStyleClass().addAll(SURFACE, "info-button");
        look.getStyleClass().add(SURFACE);
        gridButton.getStyleClass().add(SURFACE);
        gridButton.setToggleable(true);
        gridButton.setSelected(true);
        gridButton.setAccessibleText("Grid");
        grid.visibleProperty().bind(gridButton.selectedProperty());
        fill.getStyleClass().add(SURFACE);
        fill.setToggleable(true);
        fill.setSelected(true);
        fill.setAccessibleText("Fill");
        fill.selectedProperty().addListener((obs, old, on) -> MobileCamera.setPreviewFill(on));
        elapsed.getStyleClass().addAll(SURFACE, "camera-elapsed");
        clock.setCycleCount(Timeline.INDEFINITE);
        elapsed.getStyleClass().addAll(TextRole.SUBHEADLINE.getStyleClass());
        Nodes.setShown(elapsed, false);
        var start = new HBox(4, close, elapsed);
        start.setAlignment(Pos.CENTER_LEFT);
        var end = new HBox(4, gridButton, fill, look, info);
        end.setAlignment(Pos.CENTER_RIGHT);
        var top = new BorderPane();
        top.setLeft(start);
        top.setRight(end);

        // bottom: Photo | Video above the thumbnail, the shutter in the middle, and the microphone
        mode.getStyleClass().add(Styles.ON_MEDIA);
        mode.setSelectedIndex(PHOTO);
        mode.selectedIndexProperty().addListener((obs, old, index) -> {
            boolean video = index.intValue() == VIDEO_MODE;
            shutter.pseudoClassStateChanged(VIDEO, video);
            shutter.setAccessibleText(video ? "Record video" : "Take photo");
            mic.setVisible(video);
        });
        shutter.getStyleClass().add("camera-shutter");
        shutter.setAccessibleText("Take photo");
        var disc = new Region();
        disc.getStyleClass().add("camera-shutter-disc");
        shutter.setGraphic(disc);
        shutter.setOnAction(event -> shoot());
        thumbnail.getStyleClass().add("camera-thumbnail");
        thumbnail.setAccessibleText("Last capture");
        thumbnail.setOnMouseClicked(event -> openCapture());
        thumbnail.setVisible(false);
        badge.getStyleClass().add("camera-play-badge");
        badge.setMouseTransparent(true);
        badge.setVisible(false);
        var thumbnailSlot = new StackPane(thumbnail, badge);
        thumbnailSlot.getStyleClass().add("camera-slot");
        mic.getStyleClass().add(SURFACE);
        mic.setToggleable(true);
        mic.setSelected(true);
        mic.setAccessibleText("Sound");
        mic.selectedProperty().addListener((obs, old, on) -> mic.setIcon(on ? Icons.MIC : Icons.MIC_OFF));
        mic.setVisible(false);
        var micSlot = new StackPane(mic);
        micSlot.getStyleClass().add("camera-slot");
        var actions = new HBox(32, thumbnailSlot, shutter, micSlot);
        actions.setAlignment(Pos.CENTER);
        var bottom = new VBox(16, mode, actions);
        bottom.setAlignment(Pos.CENTER);
        bottom.setFillWidth(false);

        overlay.setTop(top);
        overlay.setBottom(bottom);
        overlay.getStyleClass().add("camera-overlay");
        // the preview covers the area under the system bars, but the controls stay out of it
        safeAreaProperty().addListener((obs, old, insets) -> StackPane.setMargin(overlay, insets));

        level.setMouseTransparent(true);
        grid.setMouseTransparent(true);
        flash.getStyleClass().add("camera-flash");
        flash.setMouseTransparent(true);
        flash.setOpacity(0);
        content.getStyleClass().addAll("camera", Styles.DARK_SCHEME);
        content.getStylesheets().add(STYLESHEET);
        content.getChildren().setAll(grid, level, flash, overlay);
    }

    @Override
    public void onShow() {
        shown = true;
        if (MobileCamera.isAvailable()) {
            startCamera();
        }
    }

    @Override
    public void onHide() {
        shown = false;
        stopCamera();
    }

    @Override
    public void onRemoved() {
        stopCamera();
    }

    // shows the controls over a new camera view, or clears the page to make room for the reason why there is none
    void setLive(boolean value) {
        if (value == live) {
            return;
        }
        live = value;
        setTopAppBarVisible(!value);
        setExtendsUnderSystemBars(value);
        // light status bar icons over the picture
        setSystemBarsAppearance(value ? MobileTheme.Appearance.DARK : null);
        setKeepScreenOn(value);
        if (value) {
            setContent(content);
            openPreview();
        } else {
            stopCamera();
            setContent(new Region());
        }
    }

    boolean isLive() {
        return live;
    }

    CameraView getPreview() {
        return preview;
    }

    boolean isSensing() {
        return sensing;
    }

    boolean isRecording() {
        return recording;
    }

    SegmentedControl getMode() {
        return mode;
    }

    Button getShutter() {
        return shutter;
    }

    IconButton getGridButton() {
        return gridButton;
    }

    IconButton getFill() {
        return fill;
    }

    IconButton getMic() {
        return mic;
    }

    Region getGrid() {
        return grid;
    }

    Region getLevel() {
        return level;
    }

    Region getHorizon() {
        return horizon;
    }

    Label getReadout() {
        return readout;
    }

    BorderPane getOverlay() {
        return overlay;
    }

    void setOnLevel(Runnable value) {
        onLevel = value;
    }

    /**
     * Turns the horizon with gravity in the plane of the screen, smoothed. The horizon does not move while the phone
     * lies flat.
     *
     * @param ax [m/s^2] the accelerometer value to the right. y points up the screen, and z points out of it.
     */
    void updateHorizon(double ax, double ay, double az) {
        boolean flat = Math.hypot(ax, ay) < FLAT;
        level.pseudoClassStateChanged(FLAT_STATE, flat);
        if (flat) {
            return;
        }
        double degrees = Math.toDegrees(Math.atan2(ax, ay));
        // In landscape the screen itself is turned by 90 degrees. This does not count as a tilt
        if (content.getWidth() > content.getHeight()) {
            degrees -= Math.copySign(90, degrees);
        }
        // two low-pass filters in a row remove more of the jitter of the hand than one, for about 0.1 s more lag
        smoothed = smooth(smoothed, degrees);
        roll = smooth(roll, smoothed);
        // The angle changes in steps, so nothing is redrawn while the phone is at rest. It has to change by a bit more
        // than half a step, so it does not flicker between two steps.
        double step = Math.round(roll / STEP) / (1 / STEP);
        if (Double.isNaN(shownRoll) || step != shownRoll && Math.abs(roll - shownRoll) >= MOVE) {
            shownRoll = step;
            horizon.setRotate(shownRoll);
            readout.setText(String.format(Locale.ROOT, "%.1f°", Math.abs(shownRoll)));
        }
        if (!leveled && Math.abs(shownRoll) <= LEVEL) {
            leveled = true;
            onLevel.run();
        } else if (leveled && Math.abs(shownRoll) > UNLEVEL) {
            leveled = false;
        }
        level.pseudoClassStateChanged(LEVEL_STATE, leveled);
    }

    private static double smooth(double last, double degrees) {
        return Double.isNaN(last) ? degrees : Math.IEEEremainder(last + SMOOTHING * Math.IEEEremainder(degrees - last, 360), 360);
    }

    // asks for the camera the first time. Without access, the page says how to allow it.
    private void startCamera() {
        MobileCamera.setPreviewFill(fill.isSelected());
        MobileCamera.requestPermission().thenAcceptAsync(status -> {
            if (!shown) {
                return;
            }
            if (status.isGranted() && MobileCamera.startPreview()) {
                if (live) {
                    openPreview();
                } else {
                    setLive(true);
                }
            } else {
                var settings = new Button("Open Settings");
                settings.setOnAction(event -> MobilePlatform.openAppSettings());
                var denied = new EmptyState(Icons.CAMERA_OFF, "No access to the camera",
                        "Allow the camera in the app's settings to see its preview.");
                denied.setAction(settings);
                setLive(false);
                setContent(denied);
            }
        }, Platform::runLater);
    }

    // opens a new camera view, and starts the accelerometer for the level
    private void openPreview() {
        if (preview == null) {
            preview = new CameraView();
            content.getChildren().addFirst(preview);
        }
        if (!sensing) {
            sensing = true;
            MobileCamera.addFailureListener(onFailure, Platform::runLater);
            MobileSensors.start(Sensor.ACCELEROMETER, LEVEL_HZ, this::onAcceleration);
        }
    }

    // finishes the recording, stops the camera and the accelerometer, and closes the view
    private void stopCamera() {
        if (recording) {
            stopRecording();
        }
        if (sensing) {
            sensing = false;
            MobileSensors.stop(Sensor.ACCELEROMETER);
            MobileCamera.removeFailureListener(onFailure);
        }
        if (preview != null) {
            // the camera can only stop once the file is complete, which blocks for up to a few 100 ms
            finishing.join();
            MobileCamera.stopPreview();
            content.getChildren().remove(preview);
            preview.close();
            preview = null;
        }
    }

    // Runs on the sensor thread. The FX thread reads the latest sample at most once per pulse.
    private void onAcceleration(long nanos, double x, double y, double z, double unused) {
        ax = x;
        ay = y;
        az = z;
        if (pending.compareAndSet(false, true)) {
            Platform.runLater(() -> {
                pending.set(false);
                if (sensing) {
                    updateHorizon(ax, ay, az);
                }
            });
        }
    }

    private void shoot() {
        if (mode.getSelectedIndex() == PHOTO) {
            takePhoto();
        } else if (recording) {
            stopRecording();
        } else {
            startRecording();
        }
    }

    // saves a photo to the cache with a flash over the preview, and then shows it in the thumbnail
    void takePhoto() {
        if (preview == null) {
            new Snackbar("No photo: the camera is not running").show(getShell());
            return;
        }
        var fade = new FadeTransition(Duration.millis(150), flash);
        fade.setFromValue(0.7);
        fade.setToValue(0);
        fade.playFromStart();
        MobileCamera.takePicture(createCacheFilePath(".jpg")).whenCompleteAsync((saved, error) -> {
            if (error != null) {
                new Snackbar("No photo: " + (error.getCause() == null ? error : error.getCause()).getMessage()).show(getShell());
            } else {
                showCapture(saved, new Image(saved.toUri().toString(), THUMBNAIL_PX, THUMBNAIL_PX, true, true, true));
            }
        }, Platform::runLater);
    }

    // Records with sound if the microphone is on and allowed. The clock starts once the permission is known.
    private void startRecording() {
        if (preview == null) {
            new Snackbar("No video: the camera is not running").show(getShell());
            return;
        }
        var file = createCacheFilePath(".mp4");
        recording = true;
        shutter.pseudoClassStateChanged(RECORDING, true);
        shutter.setAccessibleText("Stop recording");
        mode.setDisable(true);
        mic.setDisable(true);
        CompletableFuture<PermissionStatus> microphone = mic.isSelected() ? MobileCamera.requestMicrophonePermission()
                : CompletableFuture.completedFuture(PermissionStatus.DENIED);
        microphone.thenAcceptAsync(status -> {
            if (recording) {
                recordingFile = file;
                seconds = 0;
                elapsed.setText(formatTime(0));
                Nodes.setShown(elapsed, true);
                clock.playFromStart();
                MobileCamera.startRecording(file, VIDEO_FPS, status.isGranted(), RECORDING_LISTENER);
            }
        }, Platform::runLater);
    }

    // finishes the file off the FX thread, because this takes up to a few 100 ms, and then updates the thumbnail
    private void stopRecording() {
        recording = false;
        clock.stop();
        Nodes.setShown(elapsed, false);
        shutter.pseudoClassStateChanged(RECORDING, false);
        shutter.setAccessibleText("Record video");
        mode.setDisable(false);
        mic.setDisable(false);
        var file = recordingFile;
        recordingFile = null;
        if (file != null) {
            finishing = CompletableFuture.runAsync(MobileCamera::stopRecording);
            finishing.thenRunAsync(() -> showCapture(file, null), Platform::runLater);
        }
    }

    private void tick() {
        elapsed.setText(formatTime(++seconds));
    }

    // a camera failure also ends the recording
    private void onFailure(MobileCamera.Failure failure) {
        if (recording) {
            stopRecording();
        }
        new Snackbar("Camera: " + failure.name().toLowerCase(Locale.ROOT).replace('_', ' ')).show(getShell());
    }

    // shows a photo in the thumbnail, or a play badge for a video
    private void showCapture(Path file, Image image) {
        capture = file;
        thumbnail.setImage(image);
        thumbnail.setVisible(true);
        badge.setVisible(image == null);
    }

    // opens a photo in the viewer, with a share button if the platform can share files, or a video in the player
    private void openCapture() {
        if (capture == null) {
            return;
        }
        if (capture.toString().endsWith(".mp4")) {
            getShell().push(new VideoPage(capture));
            return;
        }
        var file = capture;
        var viewer = new PhotoViewer(List.of(new Image(file.toUri().toString(), true)));
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var bar = new HBox(8, new IconButton(Icons.CLOSE, viewer::hide), spacer);
        bar.setAlignment(Pos.CENTER_LEFT);
        if (MobileFiles.isAvailable()) {
            var share = new IconButton(Icons.SHARE, () -> MobileFiles.shareFiles(List.of(file), "Photo"));
            share.setAccessibleText("Share");
            bar.getChildren().add(share);
        }
        viewer.setTopBar(bar);
        viewer.show(thumbnail);
    }

    private static Path createCacheFilePath(String extension) {
        return MobilePlatform.getCacheDirectory().resolve("camera-" + FILE_TIME.format(LocalDateTime.now()) + extension);
    }

    private static String formatTime(int seconds) {
        return String.format(Locale.ROOT, "● %02d:%02d", seconds / 60, seconds % 60);
    }

    // two lines across and two down at the thirds
    private static final class Grid extends Pane {

        Grid() {
            for (int i = 0; i < 4; i++) {
                var line = new Region();
                line.getStyleClass().add("camera-grid-line");
                getChildren().add(line);
            }
            getStyleClass().add("camera-grid");
        }

        @Override
        protected void layoutChildren() {
            double width = getWidth();
            double height = getHeight();
            for (int i = 0; i < 2; i++) {
                getChildren().get(i).resizeRelocate(snapPositionX(width * (i + 1) / 3), 0, 1, height);
                getChildren().get(2 + i).resizeRelocate(0, snapPositionY(height * (i + 1) / 3), width, 1);
            }
        }

    }

    // fixed ticks at the sides, the horizon that turns between them, and the angle below
    private StackPane createLevel() {
        var left = new Region();
        var right = new Region();
        left.getStyleClass().add("camera-level-tick");
        right.getStyleClass().add("camera-level-tick");
        var gap = new Region();
        gap.getStyleClass().add("camera-level-gap");
        var ticks = new HBox(left, gap, right);
        ticks.setAlignment(Pos.CENTER);
        ticks.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        horizon.getStyleClass().add("camera-horizon");
        readout.getStyleClass().add("camera-level-text");
        readout.getStyleClass().addAll(TextRole.FOOTNOTE.getStyleClass());
        StackPane.setMargin(readout, new Insets(READOUT_OFFSET, 0, 0, 0));
        var pane = new StackPane(ticks, horizon, readout);
        pane.getStyleClass().add("camera-level");
        pane.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        return pane;
    }

    private static final String STYLESHEET = CameraPage.class.getResource("camera.css").toExternalForm();
    private static final String SURFACE = "camera-surface";
    private static final PseudoClass VIDEO = PseudoClass.getPseudoClass("video");
    private static final PseudoClass RECORDING = PseudoClass.getPseudoClass("recording");
    private static final PseudoClass LEVEL_STATE = PseudoClass.getPseudoClass("level");
    private static final PseudoClass FLAT_STATE = PseudoClass.getPseudoClass("flat");
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT);
    private static final Icon GRID = Icon.ofPath("grid", "Grid", "M3 9h18M3 15h18M9 3v18M15 3v18");
    private static final Icon FILL = Icon.ofPath("fill", "Fill", "M4 9V4h5M15 4h5v5M20 15v5h-5M9 20H4v-5");
    private static final MobileCamera.RecordingListener RECORDING_LISTENER = new MobileCamera.RecordingListener() {

        @Override
        public void onStarted(int width, int height, int fps, int rotationDegrees, boolean audio) {
        }

        @Override
        public void onFrame(MobileCamera.Frame frame) {
        }

    };
    private static final int PHOTO = 0;
    private static final int VIDEO_MODE = 1;
    private static final int VIDEO_FPS = 30;
    // [Hz] the sample rate of the accelerometer
    private static final double LEVEL_HZ = 60;
    // [px] the size of the thumbnail image
    private static final double THUMBNAIL_PX = 96;
    // [px] the offset of the angle text below the horizon
    private static final double READOUT_OFFSET = 44;
    // [m/s^2] the phone lies flat if the gravity in the plane of the screen is below this
    private static final double FLAT = 1.5;
    // [1] the weight of a new sample in the low-pass filters
    private static final double SMOOTHING = 0.15;
    // [deg] the step size of the shown angle
    private static final double STEP = 0.1;
    // [deg] the change that is needed to update the shown angle
    private static final double MOVE = 0.06;
    // [deg] within this the phone is level
    private static final double LEVEL = 0.5;
    // [deg] beyond this the phone is no longer level
    private static final double UNLEVEL = 1.0;

    private final StackPane content = new StackPane();
    private final Grid grid = new Grid();
    private final Region horizon = new Region();
    private final Label readout = new Label("0.0°");
    private final StackPane level = createLevel();
    private final Region flash = new Region();
    private final BorderPane overlay = new BorderPane();
    private final IconButton close = new IconButton(Icons.CLOSE, button -> MobileRoot.of(button).back());
    private final IconButton gridButton = new IconButton(GRID, () -> {
    });
    private final IconButton fill = new IconButton(FILL, () -> {
    });
    private final IconButton look = AppearanceButton.create();
    private final IconButton info = new IconButton(Icons.INFO, DemoButtons::showInfo);
    private final Label elapsed = new Label();
    private final SegmentedControl mode = new SegmentedControl("Photo", "Video");
    private final Button shutter = new Button();
    private final ImageRegion thumbnail = new ImageRegion();
    private final Node badge = Icons.PLAY.create();
    private final IconButton mic = new IconButton(Icons.MIC, () -> {
    });
    private final Timeline clock = new Timeline(new KeyFrame(Duration.seconds(1), event -> tick()));
    private final AtomicBoolean pending = new AtomicBoolean();
    private final Consumer<MobileCamera.Failure> onFailure = this::onFailure;
    private Runnable onLevel = () -> MobilePlatform.playHaptic(MobilePlatform.Haptic.SELECTION);
    private volatile double ax;
    private volatile double ay;
    private volatile double az;
    private double smoothed = Double.NaN;
    private double roll = Double.NaN;
    private double shownRoll = Double.NaN;
    private boolean leveled;
    private boolean live;
    private boolean shown;
    private boolean sensing;
    private boolean recording;
    private int seconds;
    private Path recordingFile;
    private CompletableFuture<Void> finishing = CompletableFuture.completedFuture(null);
    private Path capture;
    private CameraView preview;

}
