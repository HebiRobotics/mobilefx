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
 * A test that runs on the FX thread in one go, as chart-fx's TestFx, on stepped time. FxTester's waitForEvents,
 * waitOut, waitFor, and advance step the controls' timers ({@link ControlClock}), the animations, and the pulses at
 * once, frame by frame. Not for a test that counts pulses against the wall clock or sleeps. A {@code @TestFactory}
 * with {@code @ExtendWith(FxTest.OnFxThread.class)} runs each of its dynamic tests the same way, each in one go of its
 * own. After a class's last test its scene leaves the stage, and whatever its tests left running is stopped.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Test
@ExtendWith(FxTest.OnFxThread.class)
public @interface FxTest {

    class OnFxThread implements InvocationInterceptor {

        @Override
        public void interceptTestMethod(Invocation<Void> invocation, ReflectiveInvocationContext<Method> context,
                                        ExtensionContext extensionContext) throws Throwable {
            onFxThread(invocation, extensionContext);
        }

        @Override
        public void interceptDynamicTest(Invocation<Void> invocation, DynamicTestInvocationContext invocationContext,
                                         ExtensionContext extensionContext) throws Throwable {
            onFxThread(invocation, extensionContext);
        }

        private static void onFxThread(Invocation<Void> invocation, ExtensionContext extensionContext) throws Throwable {
            FxTester.startOrAttach();
            if (!Boolean.getBoolean(FxTester.FIXED_PULSE_LENGTH)) {
                throw new IllegalStateException("JavaFX was started before FxTester, or com.sun.scenario.animation.fixed.pulse.length is false: let FxTester start the toolkit, or set -Dcom.sun.scenario.animation.fixed.pulse.length=true in surefire's systemPropertyVariables");
            }
            outermostClass(extensionContext).getStore(Namespace.create(FxTest.class))
                    .computeIfAbsent(COME_TO_REST, key -> FxTester::comeToRest, AutoCloseable.class);
            var error = new Throwable[1];
            FxTester.runAndWait(() -> {
                ControlClock.step(true);
                FxTester.holdPulses(true);
                try {
                    invocation.proceed();
                } catch (Throwable e) {
                    error[0] = e;
                } finally {
                    FxTester.holdPulses(false);
                    ControlClock.step(false);
                }
                return null;
            }, FxTester.FX_TEST_TIMEOUT_MILLIS);
            if (error[0] != null) {
                throw error[0];
            }
        }

        // whose store JUnit closes after its last test, the outer class for a @Nested one
        private static ExtensionContext outermostClass(ExtensionContext context) {
            var outermost = context;
            for (var parent = context.getParent(); parent.isPresent() && parent.get().getTestClass().isPresent(); parent = parent.get().getParent()) {
                outermost = parent.get();
            }
            return outermost;
        }

        private static final String COME_TO_REST = "comeToRest";

    }

}
