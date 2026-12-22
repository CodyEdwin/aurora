package com.codyedwin.aurora.audio;

import java.io.ByteArrayOutputStream;
import java.util.Random;

/**
 * Tiny deterministic sound synthesizer used to build every SFX clip at runtime (no audio files
 * ship with the game). Produces 22.05 kHz mono 16-bit PCM WAV byte arrays from layered oscillators,
 * filtered noise bursts and envelopes. Pure Java — unit-testable without an audio device.
 */
public final class Synth {
    public static final int SAMPLE_RATE = 22050;

    private Synth() {
    }

    /** Mutable mono sample buffer with mixing helpers. */
    public static final class Buf {
        public final float[] s;
        public final int rate = SAMPLE_RATE;

        public Buf(float seconds) {
            this(Math.max(1, Math.round(seconds * SAMPLE_RATE)));
        }

        public Buf(int samples) {
            s = new float[samples];
        }

        public int length() {
            return s.length;
        }

        /** Adds an exponentially decaying sine tone. */
        public Buf tone(float startSec, float durSec, float freq, float amp, float decay) {
            int start = Math.round(startSec * rate);
            int n = Math.round(durSec * rate);
            for (int i = 0; i < n && start + i < s.length; i++) {
                if (start + i < 0) continue;
                float t = i / (float) rate;
                float env = (float) Math.exp(-t * decay) * Math.min(1f, i / (0.004f * rate));
                s[start + i] += (float) Math.sin(2.0 * Math.PI * (freq + freq * 0.12f * env) * t) * amp * env;
            }
            return this;
        }

        /** Adds a pitch-swept sine (from -> to over dur). */
        public Buf sweep(float startSec, float durSec, float f0, float f1, float amp, float decay) {
            int start = Math.round(startSec * rate);
            int n = Math.round(durSec * rate);
            double phase = 0;
            for (int i = 0; i < n && start + i < s.length; i++) {
                if (start + i < 0) continue;
                float t = i / (float) n;
                float tSec = i / (float) rate;
                float f = f0 + (f1 - f0) * t;
                phase += 2.0 * Math.PI * f / rate;
                float env = (float) Math.exp(-tSec * decay) * Math.min(1f, i / (0.003f * rate));
                s[start + i] += (float) Math.sin(phase) * amp * env;
            }
            return this;
        }

        /** Adds a decaying noise burst with a one-pole low-pass (alpha 1 = white, small = dark). */
        public Buf noise(long seed, float startSec, float durSec, float amp, float decay, float lowpassAlpha) {
            Random rnd = new Random(seed);
            int start = Math.round(startSec * rate);
            int n = Math.round(durSec * rate);
            float lp = 0f;
            for (int i = 0; i < n && start + i < s.length; i++) {
                if (start + i < 0) continue;
                float tSec = i / (float) rate;
                float white = rnd.nextFloat() * 2f - 1f;
                lp += (white - lp) * lowpassAlpha;
                float env = (float) Math.exp(-tSec * decay) * Math.min(1f, i / (0.002f * rate));
                s[start + i] += lp * amp * env;
            }
            return this;
        }

        /** Adds a soft triangle-ish tone for musical UI cues. */
        public Buf note(float startSec, float durSec, float freq, float amp) {
            int start = Math.round(startSec * rate);
            int n = Math.round(durSec * rate);
            for (int i = 0; i < n && start + i < s.length; i++) {
                if (start + i < 0) continue;
                float tSec = i / (float) rate;
                float env = (float) Math.min(1f, i / (0.008f * rate)) * (float) Math.exp(-tSec * 5.5f);
                float ph = (float) (2.0 * Math.PI * freq * tSec);
                float tri = (float) (Math.asin(Math.sin(ph)) * 2.0 / Math.PI);
                s[start + i] += (tri * 0.7f + (float) Math.sin(ph) * 0.3f) * amp * env;
            }
            return this;
        }

        /** Normalises to a target peak and applies a short fade-out to avoid clicks. */
        public Buf finish(float peak) {
            float max = 1e-6f;
            for (float v : s) max = Math.max(max, Math.abs(v));
            float g = peak / max;
            int fade = Math.min(s.length, Math.round(0.006f * rate));
            for (int i = 0; i < s.length; i++) {
                s[i] *= g;
                if (i >= s.length - fade) s[i] *= (s.length - i) / (float) fade;
            }
            return this;
        }

        /** Root-mean-square level (used by tests and gain decisions). */
        public float rms() {
            double sum = 0;
            for (float v : s) sum += v * v;
            return (float) Math.sqrt(sum / Math.max(1, s.length));
        }

        /** Encodes the buffer as a 16-bit mono PCM WAV byte array. */
        public byte[] toWav() {
            int dataLen = s.length * 2;
            ByteArrayOutputStream out = new ByteArrayOutputStream(44 + dataLen);
            writeAscii(out, "RIFF");
            writeIntLE(out, 36 + dataLen);
            writeAscii(out, "WAVE");
            writeAscii(out, "fmt ");
            writeIntLE(out, 16);
            writeShortLE(out, 1); // PCM
            writeShortLE(out, 1); // mono
            writeIntLE(out, rate);
            writeIntLE(out, rate * 2);
            writeShortLE(out, 2);
            writeShortLE(out, 16);
            writeAscii(out, "data");
            writeIntLE(out, dataLen);
            for (float v : s) {
                int pcm = Math.round(Math.max(-1f, Math.min(1f, v)) * 32767f);
                out.write(pcm & 0xFF);
                out.write((pcm >> 8) & 0xFF);
            }
            return out.toByteArray();
        }
    }

    private static void writeAscii(ByteArrayOutputStream o, String s) {
        for (int i = 0; i < s.length(); i++) o.write(s.charAt(i));
    }

    private static void writeIntLE(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF);
        o.write((v >> 8) & 0xFF);
        o.write((v >> 16) & 0xFF);
        o.write((v >> 24) & 0xFF);
    }

    private static void writeShortLE(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF);
        o.write((v >> 8) & 0xFF);
    }
}
