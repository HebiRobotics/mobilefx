package us.hebi.mobile.ui.controls;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.InvocationInterceptor;
import org.junit.jupiter.api.extension.ReflectiveInvocationContext;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Method;

/**
 * A test that runs on the FX thread in one go, as chart-fx's TestFx, on stepped time: FxPlatform's waitForEvents,
 * waitOut, waitFor and advance step the controls' timers ({@link ControlClock}), the animations and the pulses at once,
 * frame by frame. Not for a test that counts pulses against the wall clock or sleeps.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Test
@ExtendWith(TestFx.OnFxThread.class)
public @interface TestFx {

    class OnFxThread implements InvocationInterceptor {

        @Override
        public void interceptTestMethod(Invocation<Void> invocation, ReflectiveInvocationContext<Method> context,
                                        ExtensionContext extensionContext) throws Throwable {
            FxPlatform.startOrAttach();
            if (!Boolean.getBoolean("com.sun.scenario.animation.fixed.pulse.length")) {
                throw new IllegalStateException("steps the animations only with -Dcom.sun.scenario.animation.fixed.pulse.length=true, see the pom");
            }
            var error = new Throwable[1];
            FxPlatform.runAndWait(() -> {
                ControlClock.step(true);
                FxPlatform.holdPulses(true);
                try {
                    invocation.proceed();
                } catch (Throwable e) {
                    error[0] = e;
                } finally {
                    FxPlatform.holdPulses(false);
                    ControlClock.step(false);
                }
            });
            if (error[0] != null) {
                throw error[0];
            }
        }

    }

}
