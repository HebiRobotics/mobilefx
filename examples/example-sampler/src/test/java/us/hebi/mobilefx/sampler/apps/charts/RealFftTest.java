package us.hebi.mobilefx.sampler.apps.charts;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link RealFft} against the plain DFT: a sine ends up in its bin, and energy is kept (Parseval).
 */
public class RealFftTest {

    @Test
    public void aSineOnABinLandsInThatBinOnly() {
        var fft = new RealFft(1024);
        float[] samples = new float[1024];
        float[] power = new float[513];
        for (int bin : new int[]{1, 21, 100, 511}) {
            for (int i = 0; i < samples.length; i++) {
                samples[i] = (float) Math.sin(2 * Math.PI * bin * i / samples.length);
            }
            fft.computePowerSpectrum(samples, power);
            // |X| = N/2 for a unit sine
            assertEquals(512.0 * 512.0, power[bin], 512.0 * 512.0 * 1e-4, "bin " + bin);
            for (int k = 0; k < power.length; k++) {
                if (k != bin) {
                    assertTrue(power[k] < 1e-3 * power[bin], "bin " + bin + " leaks into " + k + ": " + power[k]);
                }
            }
        }
    }

    @Test
    public void dcAndNyquistLandAtTheEnds() {
        var fft = new RealFft(16);
        float[] samples = new float[16];
        float[] power = new float[9];
        for (int i = 0; i < samples.length; i++) {
            samples[i] = 1 + ((i & 1) == 0 ? 0.5f : -0.5f);
        }
        fft.computePowerSpectrum(samples, power);
        assertEquals(16.0 * 16.0, power[0], 1e-3, "dc");
        assertEquals(8.0 * 8.0, power[8], 1e-3, "nyquist");
        for (int k = 1; k < 8; k++) {
            assertEquals(0, power[k], 1e-6, "bin " + k);
        }
    }

    @Test
    public void matchesTheDftAndKeepsEnergy() {
        int n = 256;
        var fft = new RealFft(n);
        var random = new Random(42);
        float[] samples = new float[n];
        double energy = 0;
        for (int i = 0; i < n; i++) {
            samples[i] = (float) random.nextGaussian();
            energy += samples[i] * samples[i];
        }
        float[] power = new float[n / 2 + 1];
        fft.computePowerSpectrum(samples, power);

        double spectral = 0;
        for (int k = 0; k <= n / 2; k++) {
            double re = 0;
            double im = 0;
            for (int i = 0; i < n; i++) {
                re += samples[i] * Math.cos(2 * Math.PI * k * i / n);
                im -= samples[i] * Math.sin(2 * Math.PI * k * i / n);
            }
            double expected = re * re + im * im;
            assertEquals(expected, power[k], 1e-4 * energy, "bin " + k);
            spectral += (k == 0 || k == n / 2 ? 1 : 2) * power[k];
        }
        // Parseval: sum x^2 = 1/N sum |X|^2 over all N bins, the upper half mirrors the lower
        assertEquals(energy, spectral / n, 1e-5 * energy);
    }

}
