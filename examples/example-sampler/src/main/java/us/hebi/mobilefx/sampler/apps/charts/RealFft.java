package us.hebi.mobilefx.sampler.apps.charts;

/**
 * Computes the power spectrum of a real signal. The even and odd samples go through an in-place iterative radix-2 FFT
 * of half the length, and the result is split into the real spectrum.
 * <p>
 * Tables and scratch buffers are created once per instance, so a transform does not allocate. An instance can only be
 * used by one thread at a time.
 */
final class RealFft {

    RealFft(int size) {
        if (size < 4 || Integer.bitCount(size) != 1) {
            throw new IllegalArgumentException("size must be a power of two of at least 4: " + size);
        }
        this.size = size;
        int half = size / 2;
        re = new float[half];
        im = new float[half];

        // e^(-2 pi i k / len) for all complex stages in one table, at index span - 1 + k, and e^(-2 pi i k / size) for
        // the split
        stageCos = new float[half];
        stageSin = new float[half];
        for (int span = 1; span < half; span <<= 1) {
            for (int k = 0; k < span; k++) {
                double angle = Math.PI * k / span;
                stageCos[span - 1 + k] = (float) Math.cos(angle);
                stageSin[span - 1 + k] = (float) -Math.sin(angle);
            }
        }
        splitCos = new float[half];
        splitSin = new float[half];
        for (int k = 0; k < half; k++) {
            double angle = 2 * Math.PI * k / size;
            splitCos[k] = (float) Math.cos(angle);
            splitSin[k] = (float) Math.sin(angle);
        }

        reversed = new int[half];
        int bits = Integer.numberOfTrailingZeros(half);
        for (int i = 0; i < half; i++) {
            reversed[i] = Integer.reverse(i) >>> (32 - bits);
        }
    }

    /**
     * Writes |X[k]|^2 of the {@code size} samples to {@code power[0..size/2]}, without normalization like the plain DFT
     * sum.
     */
    void computePowerSpectrum(float[] samples, float[] power) {
        int half = size / 2;

        // the even samples as real, the odd ones as imaginary parts, in bit-reversed order
        for (int i = 0; i < half; i++) {
            int j = reversed[i];
            re[j] = samples[2 * i];
            im[j] = samples[2 * i + 1];
        }

        for (int len = 2; len <= half; len <<= 1) {
            int span = len >> 1;
            for (int start = 0; start < half; start += len) {
                for (int k = 0; k < span; k++) {
                    float wr = stageCos[span - 1 + k];
                    float wi = stageSin[span - 1 + k];
                    int a = start + k;
                    int b = a + span;
                    float tr = re[b] * wr - im[b] * wi;
                    float ti = re[b] * wi + im[b] * wr;
                    re[b] = re[a] - tr;
                    im[b] = im[a] - ti;
                    re[a] += tr;
                    im[a] += ti;
                }
            }
        }

        // X[k] = E[k] + e^(-2 pi i k / size) O[k], with E and O from Z[k] and conj(Z[half - k])
        float dc = re[0] + im[0];
        float nyquist = re[0] - im[0];
        power[0] = dc * dc;
        power[half] = nyquist * nyquist;
        for (int k = 1; k < half; k++) {
            float ar = re[k];
            float ai = im[k];
            float br = re[half - k];
            float bi = im[half - k];
            float er = 0.5f * (ar + br);
            float ei = 0.5f * (ai - bi);
            float or = 0.5f * (ai + bi);
            float oi = -0.5f * (ar - br);
            float c = splitCos[k];
            float s = splitSin[k];
            float xr = er + c * or + s * oi;
            float xi = ei + c * oi - s * or;
            power[k] = xr * xr + xi * xi;
        }
    }

    private final int size;
    private final float[] re;
    private final float[] im;
    private final float[] stageCos;
    private final float[] stageSin;
    private final float[] splitCos;
    private final float[] splitSin;
    private final int[] reversed;

}
