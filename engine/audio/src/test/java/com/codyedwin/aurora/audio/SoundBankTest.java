package com.codyedwin.aurora.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SoundBankTest {
    @Test
    void everyClipIsSynthesizedAsValidNonSilentWav() {
        SoundBank bank = new SoundBank();
        assertEquals(SoundId.values().length, bank.count());
        for (SoundId id : SoundId.values()) {
            Synth.Buf buf = bank.clip(id);
            assertTrue(buf.rms() > 0.004f, id + " is silent");
            byte[] wav = bank.wav(id);
            // RIFF header + fmt + data chunk.
            assertEquals('R', wav[0]);
            assertEquals('I', wav[1]);
            assertEquals('F', wav[2]);
            assertEquals('F', wav[3]);
            assertEquals(44 + buf.length() * 2, wav.length);
            assertEquals(22050, (wav[24] & 0xFF) | ((wav[25] & 0xFF) << 8) | ((wav[26] & 0xFF) << 16));
            float peak = 0f;
            for (float v : buf.s) peak = Math.max(peak, Math.abs(v));
            assertTrue(peak <= 1.0f && peak > 0.1f, id + " peak " + peak);
        }
    }

    @Test
    void synthesisIsDeterministic() {
        SoundBank a = new SoundBank();
        SoundBank b = new SoundBank();
        byte[] wa = a.wav(SoundId.RIFLE_SHOT);
        byte[] wb = b.wav(SoundId.RIFLE_SHOT);
        assertEquals(wa.length, wb.length);
        for (int i = 0; i < wa.length; i++) {
            assertEquals(wa[i], wb[i], "byte " + i);
        }
    }
}
