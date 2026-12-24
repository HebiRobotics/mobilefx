package us.hebi.mobilefx.testing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.DynamicTestInvocationContext;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;
import org.junit.jupiter.api.extension.InvocationInterceptor;
import org.junit.jupiter.api.extension.ReflectiveInvocationContext;
import us.hebi.mobilefx.controls.ControlClock;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Method;

/**
 * A test that runs completely on the FX thread and controls the time. The methods waitForEvents, waitFor, and advance
 * of {@link FxTestToolkit} don't wait in real time. They immediately step the timers of the controls
 * ({@link ControlClock}), the animations, and the pulses, frame by frame. This does not work for tests that sleep or
 * compare pulses with the wall clock.
 * <p>
 * A {@code @TestFactory} with {@code @ExtendWith(FxTest.FxThreadExtension.class)} runs each dynamic test the same way.
 * <p>
 * After the last test of a class, the scene is removed from the stage, and all animations that are still running are
 * stopped.
 * <p>
 * Similar to TestFx in chart-fx.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Test
@ExtendWith(FxTest.FxThreadExtension.class)
public @interface FxTest {

    class FxThreadExtension implements InvocationInterceptor {

        @Override
        public void interceptTestMethod(Invocation<Void> invocation, ReflectiveInvocationContext<Method> context,
                                        ExtensionContext extensionContext) throws Throwable {
            runOnFxThread(invocation, extensionContext);
        }

        @Override
        public void interceptDynamicTest(Invocation<Void> invocation, DynamicTestInvocationContext invocationContext,
                                         ExtensionContext extensionContext) throws Throwable {
            runOnFxThread(invocation, extensionContext);
        }

        private static void runOnFxThread(Invocation<Void> invocation, ExtensionContext extensionContext) throws Throwable {
            FxTestToolkit.ensureStarted();
            if (!Boolean.getBoolean(FxTestToolkit.FIXED_PULSE_LENGTH)) {
                throw new IllegalStateException("JavaFX was started before FxTestToolkit, or com.sun.scenario.animation.fixed.pulse.length is false: let FxTestToolkit start the toolkit, or set -Dcom.sun.scenario.animation.fixed.pulse.length=true in surefire's systemPropertyVariables");
            }
            findOutermostClass(extensionContext).getStore(Namespace.create(FxTest.class))
                    .computeIfAbsent(CLEAR_STAGE_AND_ANIMATIONS, key -> FxTestToolkit::clearStageAndAnimations, AutoCloseable.class);
            var error = new Throwable[1];
            FxTestToolkit.runAndWait(() -> {
                ControlClock.setMode(ControlClock.Mode.MANUAL);
                FxTestToolkit.pauseToolkitPulses();
                try {
                    invocation.proceed();
                } catch (Throwable e) {
                    error[0] = e;
                } finally {
                    FxTestToolkit.resumeToolkitPulses();
                    ControlClock.setMode(ControlClock.Mode.SYSTEM);
                }
                return null;
            });
            if (error[0] != null) {
                throw error[0];
            }
        }

        // The extension context of the outermost class, also for a test in a @Nested class. JUnit closes the store of
        // this context after the last test.
        private static ExtensionContext findOutermostClass(ExtensionContext context) {
            var outermost = context;
            for (var parent = context.getParent(); parent.isPresent() && parent.get().getTestClass().isPresent(); parent = parent.get().getParent()) {
                outermost = parent.get();
            }
            return outermost;
        }

        private static final String CLEAR_STAGE_AND_ANIMATIONS = "clearStageAndAnimations";

    }

}
