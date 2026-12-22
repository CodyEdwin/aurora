package com.codyedwin.aurora.audio;

import java.util.EnumMap;
import java.util.Map;

/** Builds every {@link SoundId} clip procedurally. Deterministic and independent of any audio device. */
public final class SoundBank {
    private final Map<SoundId, Synth.Buf> clips = new EnumMap<>(SoundId.class);

    public SoundBank() {
        clips.put(SoundId.RIFLE_SHOT, new Synth.Buf(0.22f)
                .noise(11, 0f, 0.12f, 0.9f, 34f, 0.55f)
                .tone(0f, 0.16f, 95f, 0.8f, 22f)
                .sweep(0f, 0.1f, 1800f, 340f, 0.35f, 30f)
                .finish(0.85f));
        clips.put(SoundId.ALT_SHOT, new Synth.Buf(0.5f)
                .sweep(0f, 0.35f, 70f, 220f, 0.8f, 6f)
                .sweep(0.02f, 0.45f, 900f, 120f, 0.6f, 7f)
                .noise(23, 0f, 0.3f, 0.8f, 11f, 0.35f)
                .finish(0.9f));
        clips.put(SoundId.DRY_FIRE, new Synth.Buf(0.07f).noise(31, 0f, 0.03f, 0.5f, 120f, 0.9f).tone(0f, 0.04f, 2400f, 0.25f, 90f).finish(0.45f));
        clips.put(SoundId.RELOAD_START, new Synth.Buf(0.26f)
                .noise(41, 0f, 0.035f, 0.6f, 90f, 0.8f).tone(0f, 0.05f, 320f, 0.4f, 60f)
                .noise(43, 0.12f, 0.04f, 0.5f, 80f, 0.6f).sweep(0.14f, 0.1f, 600f, 300f, 0.3f, 30f)
                .finish(0.5f));
        clips.put(SoundId.RELOAD_END, new Synth.Buf(0.24f)
                .noise(51, 0f, 0.04f, 0.6f, 90f, 0.7f).tone(0.05f, 0.07f, 520f, 0.45f, 40f)
                .tone(0.1f, 0.1f, 880f, 0.4f, 35f).finish(0.55f));
        clips.put(SoundId.HIT_WORLD, new Synth.Buf(0.12f).noise(61, 0f, 0.07f, 0.7f, 70f, 0.5f).tone(0f, 0.06f, 180f, 0.4f, 65f).finish(0.5f));
        clips.put(SoundId.HIT_ENEMY, new Synth.Buf(0.2f).tone(0f, 0.18f, 1350f, 0.5f, 38f).tone(0.01f, 0.14f, 2100f, 0.3f, 48f).noise(71, 0f, 0.08f, 0.4f, 70f, 0.7f).finish(0.6f));
        clips.put(SoundId.ENEMY_DIED, new Synth.Buf(0.7f)
                .sweep(0f, 0.5f, 420f, 60f, 0.7f, 5f).noise(81, 0f, 0.5f, 0.7f, 9f, 0.3f)
                .tone(0.12f, 0.3f, 90f, 0.5f, 12f).finish(0.8f));
        clips.put(SoundId.ENEMY_SPOT, new Synth.Buf(0.3f).note(0f, 0.09f, 920f, 0.5f).note(0.1f, 0.12f, 1220f, 0.5f).finish(0.5f));
        clips.put(SoundId.ENEMY_ATTACK, new Synth.Buf(0.25f).sweep(0f, 0.2f, 1500f, 500f, 0.5f, 16f).noise(91, 0f, 0.1f, 0.4f, 40f, 0.8f).finish(0.5f));
        clips.put(SoundId.PLAYER_HIT, new Synth.Buf(0.3f).tone(0f, 0.22f, 110f, 0.8f, 18f).noise(101, 0f, 0.15f, 0.6f, 28f, 0.4f).sweep(0f, 0.12f, 500f, 180f, 0.4f, 25f).finish(0.8f));
        clips.put(SoundId.PLAYER_DIED, new Synth.Buf(1.2f).sweep(0f, 1.0f, 300f, 50f, 0.7f, 3f).tone(0.1f, 0.9f, 70f, 0.5f, 3f).noise(111, 0f, 0.8f, 0.5f, 4f, 0.2f).finish(0.8f));
        clips.put(SoundId.PICKUP, new Synth.Buf(0.26f).note(0f, 0.1f, 880f, 0.5f).note(0.07f, 0.16f, 1320f, 0.5f).finish(0.55f));
        clips.put(SoundId.MINE_BEAM, new Synth.Buf(0.5f).tone(0f, 0.5f, 160f, 0.4f, 0.5f).tone(0f, 0.5f, 243f, 0.25f, 0.5f).noise(121, 0f, 0.5f, 0.25f, 0.5f, 0.9f).finish(0.35f));
        clips.put(SoundId.MINE_TICK, new Synth.Buf(0.09f).sweep(0f, 0.07f, 700f, 1300f, 0.35f, 50f).noise(131, 0f, 0.04f, 0.25f, 80f, 0.9f).finish(0.3f));
        clips.put(SoundId.ORE_DEPLETED, new Synth.Buf(0.55f).note(0f, 0.16f, 660f, 0.45f).note(0.08f, 0.16f, 990f, 0.45f).note(0.16f, 0.24f, 1320f, 0.45f).finish(0.55f));
        clips.put(SoundId.INTERACT, new Synth.Buf(0.28f).note(0f, 0.1f, 740f, 0.5f).note(0.08f, 0.16f, 1110f, 0.5f).finish(0.5f));
        clips.put(SoundId.QUEST_COMPLETE, new Synth.Buf(0.9f).note(0f, 0.22f, 523f, 0.45f).note(0.12f, 0.22f, 659f, 0.45f).note(0.24f, 0.24f, 784f, 0.45f).note(0.36f, 0.45f, 1047f, 0.5f).finish(0.55f));
        clips.put(SoundId.LEVEL_UP, new Synth.Buf(1.0f).note(0f, 0.18f, 392f, 0.45f).note(0.1f, 0.18f, 523f, 0.45f).note(0.2f, 0.18f, 659f, 0.45f).note(0.3f, 0.2f, 784f, 0.45f).note(0.42f, 0.5f, 1047f, 0.55f).finish(0.6f));
        clips.put(SoundId.JUMP, new Synth.Buf(0.2f).sweep(0f, 0.16f, 240f, 520f, 0.4f, 18f).noise(141, 0f, 0.12f, 0.25f, 30f, 0.3f).finish(0.4f));
        clips.put(SoundId.LAND, new Synth.Buf(0.22f).tone(0f, 0.16f, 90f, 0.8f, 26f).noise(151, 0f, 0.1f, 0.5f, 45f, 0.3f).finish(0.6f));
        clips.put(SoundId.DASH, new Synth.Buf(0.3f).sweep(0f, 0.26f, 300f, 1700f, 0.5f, 10f).noise(161, 0f, 0.26f, 0.55f, 12f, 0.25f).finish(0.55f));
        clips.put(SoundId.FOOTSTEP, new Synth.Buf(0.12f).noise(171, 0f, 0.07f, 0.7f, 70f, 0.32f).tone(0f, 0.05f, 120f, 0.3f, 75f).finish(0.32f));
        clips.put(SoundId.UI_CLICK, new Synth.Buf(0.09f).note(0f, 0.07f, 980f, 0.5f).finish(0.4f));
        clips.put(SoundId.UI_HOVER, new Synth.Buf(0.05f).note(0f, 0.04f, 620f, 0.3f).finish(0.22f));
        clips.put(SoundId.VICTORY, new Synth.Buf(1.6f).note(0f, 0.3f, 523f, 0.45f).note(0.15f, 0.3f, 659f, 0.45f).note(0.3f, 0.3f, 784f, 0.45f)
                .note(0.45f, 0.3f, 1047f, 0.5f).note(0.65f, 0.85f, 1319f, 0.5f).note(0.65f, 0.85f, 659f, 0.3f).finish(0.6f));
        // 4 s seamless-ish wind bed: two overlapping dark noise layers plus slow amplitude swell.
        Synth.Buf wind = new Synth.Buf(4.0f);
        wind.noise(181, 0f, 4.0f, 0.5f, 0.05f, 0.015f);
        wind.noise(183, 0f, 4.0f, 0.35f, 0.05f, 0.035f);
        for (int i = 0; i < wind.length(); i++) {
            float t = i / (float) wind.rate;
            float env = 0.5f + 0.5f * (float) Math.sin(6.2831853f * t / 4.0f - 1.5708f);
            float edge = Math.min(1f, Math.min(i, wind.length() - i) / (0.25f * wind.rate));
            wind.s[i] *= (0.35f + 0.65f * env) * edge;
        }
        clips.put(SoundId.AMBIENCE_WIND, wind.finish(0.3f));
    }

    public Synth.Buf clip(SoundId id) {
        return clips.get(id);
    }

    public byte[] wav(SoundId id) {
        return clips.get(id).toWav();
    }

    public int count() {
        return clips.size();
    }
}
