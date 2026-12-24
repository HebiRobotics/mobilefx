package us.hebi.mobilefx.host;

import javafx.animation.AnimationTimer;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.NativeViewHandle;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * On the desktop, landscape follows the window of the app
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
@Tag("theme-install")
public class MobileFxTest {

    @BeforeAll
    public static void startFx() throws Exception {
        System.setProperty("glass.platform", "Headless");
        var started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyRunning) {
            started.countDown();
        }
        started.await();
        Platform.setImplicitExit(false);
    }

    @Test
    public void animationNanosIsTheClockOfTheAnimationTimer() throws Exception {
        var order = new CompletableFuture<long[]>();
        Platform.runLater(() -> {
            long before = MobileFx.animationNanos();
            new AnimationTimer() {
                @Override
                public void handle(long now) {
                    stop();
                    order.complete(new long[]{before, now, MobileFx.animationNanos()});
                }
            }.start();
        });
        long[] nanos = order.get();
        assertTrue(nanos[0] <= nanos[1] && nanos[1] <= nanos[2], nanos[0] + " " + nanos[1] + " " + nanos[2]);
    }

    @AfterEach
    public void hideStage() {
        onFx(() -> {
            if (stage != null) {
                stage.hide();
            }
            return null;
        });
    }

    @Test
    public void landscapeFollowsTheWindow() {
        onFx(() -> {
            stage = new Stage();
            stage.setScene(new Scene(new StackPane(), 400, 800));
            stage.show();
            MobileFx.setStage(stage);
            assertFalse(MobileFx.landscapeProperty().get(), "400x800");

            stage.setWidth(800);
            stage.setHeight(400);
            return null;
        });
        awaitScene(true);
        onFx(() -> {
            assertTrue(MobileFx.landscapeProperty().get(), "800x400");
            stage.setWidth(400);
            stage.setHeight(800);
            return null;
        });
        awaitScene(false);
        onFx(() -> {
            assertFalse(MobileFx.landscapeProperty().get(), "back to 400x800");
            return null;
        });
    }

    @Test
    public void appTurnsShowPasswordsOnOnTheDesktop() {
        onFx(() -> {
            assertFalse(MobileFx.showPasswordsProperty().get(), "off by default");
            MobileFx.setShowPasswords(true);
            assertTrue(MobileFx.showPasswordsProperty().get());
            MobileFx.readDisplay();
            assertTrue(MobileFx.showPasswordsProperty().get(), "kept over a display report");
            MobileFx.setShowPasswords(false);
            assertFalse(MobileFx.showPasswordsProperty().get());
            return null;
        });
    }

    // uses the size of the scene, since a Stage has none before it is shown
    @Test
    public void landscapeFollowsTheScene() {
        onFx(() -> {
            stage = new Stage();
            stage.setScene(new Scene(new StackPane(), 800, 400));
            MobileFx.setStage(stage);
            assertTrue(MobileFx.landscapeProperty().get(), "800x400");

            stage.setScene(new Scene(new StackPane(), 400, 800));
            assertFalse(MobileFx.landscapeProperty().get(), "a new 400x800 scene");

            stage.setScene(null);
            stage.setWidth(800);
            stage.setHeight(400);
            assertTrue(MobileFx.landscapeProperty().get(), "the Stage without a scene");
            return null;
        });
    }

    @Test
    public void throwsOffTheFxThread() {
        onFx(MobileFx::systemDarkProperty);
        var error = assertThrows(IllegalStateException.class, MobileFx::checkFxThread);
        assertTrue(error.getMessage().endsWith(Thread.currentThread().getName()), error.getMessage());
        onFx(() -> {
            MobileFx.checkFxThread();
            return null;
        });
    }

    // uses a new copy of the package, because MobileFx may already have started in this JVM
    @Test
    public void usableAfterAUseOffTheFxThread() throws Exception {
        try (var loader = new FreshPackage()) {
            MethodHandle dark = MethodHandles.publicLookup().findStatic(loader.loadClass(MobileFx.class.getName()),
                    "systemDarkProperty", MethodType.methodType(ReadOnlyBooleanProperty.class));
            Throwable offThread = assertThrows(Throwable.class, () -> dark.invoke());
            assertNotNull(onFx(() -> {
                try {
                    return (ReadOnlyBooleanProperty) dark.invoke();
                } catch (Throwable t) {
                    throw new AssertionError("on the FX thread after a use off it", t);
                }
            }));
            assertInstanceOf(IllegalStateException.class, offThread);
            assertTrue(offThread.getMessage().endsWith(Thread.currentThread().getName()), offThread.getMessage());
        }
    }

    @Test
    public void nativeViewFollowsTheAppearanceWhileShown() throws Exception {
        FxTestToolkit.useTheme(MobileTheme.getPlatform(), ColorScheme.LIGHT);
        var seen = new ArrayList<MobilePlatform.Appearance>();
        var handle = NativeViewHandle.of(9);
        handle.setAppearanceHandler(seen::add);
        var view = onFx(() -> MobileFx.createNativeView(handle));
        assertEquals(List.of(MobilePlatform.Appearance.LIGHT), seen, "at creation");

        view.setPrefSize(200, 100);
        var root = new Pane(view);
        var scene = FxTestToolkit.showScene(() -> new Scene(root, 300, 400), 300, 400);
        FxTestToolkit.runAndWait(() -> FxTestToolkit.runLayoutPulse(scene));
        FxTestToolkit.runAndWait(() -> MobileTheme.setAppearance(MobileTheme.Appearance.DARK));
        assertEquals(List.of(MobilePlatform.Appearance.LIGHT, MobilePlatform.Appearance.LIGHT, MobilePlatform.Appearance.DARK), seen, "shown, then dark");

        FxTestToolkit.runAndWait(() -> {
            root.getChildren().clear();
            MobileTheme.setAppearance(MobileTheme.Appearance.LIGHT);
        });
        assertEquals(3, seen.size(), "out of the scene");
        FxTestToolkit.resetTheme();
    }

    // a resized window resizes its scene in a later event
    private static void awaitScene(boolean landscape) {
        var resized = new CompletableFuture<Void>();
        onFx(() -> {
            var scene = stage.getScene();
            InvalidationListener check = observable -> {
                if (scene.getWidth() > scene.getHeight() == landscape) {
                    resized.complete(null);
                }
            };
            scene.widthProperty().addListener(check);
            scene.heightProperty().addListener(check);
            check.invalidated(null);
            return null;
        });
        try {
            resized.get();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static <T> T onFx(Supplier<T> work) {
        var result = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try {
                result.complete(work.get());
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        try {
            return result.get();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static Stage stage;

    // Loads the main classes of this package again, and all other classes with the loader of the test
    private static final class FreshPackage extends URLClassLoader {

        FreshPackage() {
            super(new URL[]{MobileFx.class.getProtectionDomain().getCodeSource().getLocation()},
                    MobileFx.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            String pkg = MobileFx.class.getPackageName() + ".";
            if (!name.startsWith(pkg) || name.indexOf('.', pkg.length()) >= 0) {
                return super.loadClass(name, resolve);
            }
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    loaded = findClass(name);
                }
                if (resolve) {
                    resolveClass(loaded);
                }
                return loaded;
            }
        }

    }

}
