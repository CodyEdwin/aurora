package com.codyedwin.aurora.audio;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Disposable;
import java.util.EnumMap;
import java.util.Map;

/**
 * Plays procedurally synthesized sound effects through LibGDX audio. When no audio backend is
 * available (headless tests/harness or {@code --mute}), calls become no-ops while keeping the
 * same API, so gameplay code never needs to branch. Sounds are written once to local storage as
 * WAV and loaded as {@link Sound} objects.
 */
public final class AudioSystem implements Disposable {
    private final Map<SoundId, Sound> sounds = new EnumMap<>(SoundId.class);
    private final Map<SoundId, Long> loops = new EnumMap<>(SoundId.class);
    private boolean enabled;
    private float masterVolume = 0.8f;
    private float sfxVolume = 0.9f;
    private long ambienceLoopId = -1;
    private boolean muted;

    /**
     * Initialises the audio backend. Safe to call when {@code Gdx.audio} is null or audio is
     * disabled; failures simply leave the system disabled.
     */
    public void initialize() {
        if (enabled) {
            return;
        }
        try {
            if (Gdx.audio == null) {
                return;
            }
            SoundBank bank = new SoundBank();
            for (SoundId id : SoundId.values()) {
                FileHandle file = Gdx.files.local("sfx/" + id.name().toLowerCase(java.util.Locale.ROOT) + ".wav");
                byte[] wav = bank.wav(id);
                file.writeBytes(wav, false);
                sounds.put(id, Gdx.audio.newSound(file));
            }
            enabled = true;
        } catch (Throwable t) {
            enabled = false;
            sounds.clear();
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled && Gdx.audio != null;
    }

    public void setMuted(boolean muted) {
        this.muted = muted;
        if (ambienceLoopId >= 0) {
            Sound wind = sounds.get(SoundId.AMBIENCE_WIND);
            if (wind != null) {
                wind.setVolume(ambienceLoopId, muted ? 0f : 0.22f * masterVolume);
            }
        }
    }

    public boolean isMuted() {
        return muted;
    }

    public void setMasterVolume(float volume) {
        masterVolume = Math.max(0f, Math.min(1f, volume));
    }

    public void setSfxVolume(float volume) {
        sfxVolume = Math.max(0f, Math.min(1f, volume));
    }

    /** Plays a non-positional UI/feedback sound with a pitch multiplier. */
    public void play(SoundId id, float volume, float pitch) {
        if (!enabled || muted) {
            return;
        }
        Sound s = sounds.get(id);
        if (s == null) {
            return;
        }
        float v = Math.max(0f, Math.min(1f, volume * sfxVolume * masterVolume));
        if (v <= 0.001f) {
            return;
        }
        s.play(v, Math.max(0.3f, Math.min(2.5f, pitch)), 0f);
    }

    public void play(SoundId id) {
        play(id, 1f, 1f);
    }

    /**
     * Plays a world-positioned sound attenuated by distance from the listener and panned left/right
     * relative to the listener's yaw (forward = (sin(yaw), -cos(yaw))).
     */
    public void playAt(SoundId id, float x, float y, float z, float listenerX, float listenerY, float listenerZ, float yawDeg, float volume, float pitch) {
        float dx = x - listenerX, dy = y - listenerY, dz = z - listenerZ;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float atten = 1f / (1f + dist * 0.09f);
        atten *= atten;
        if (atten < 0.02f || !enabled || muted) {
            return;
        }
        Sound s = sounds.get(id);
        if (s == null) {
            return;
        }
        float yaw = (float) Math.toRadians(yawDeg);
        float rightX = (float) Math.cos(yaw), rightZ = (float) Math.sin(yaw);
        float pan = dist > 0.01f ? (dx * rightX + dz * rightZ) / dist : 0f;
        float v = Math.max(0f, Math.min(1f, volume * atten * sfxVolume * masterVolume));
        s.play(v, Math.max(0.3f, Math.min(2.5f, pitch)), Math.max(-1f, Math.min(1f, pan)));
    }

    /** Starts a looping sound (e.g. the mining beam) if it is not already playing. */
    public void startLoop(SoundId id, float volume, float pitch) {
        if (!enabled || muted || loops.containsKey(id)) {
            return;
        }
        Sound s = sounds.get(id);
        if (s != null) {
            loops.put(id, s.loop(Math.max(0f, Math.min(1f, volume * sfxVolume * masterVolume)), Math.max(0.3f, Math.min(2.5f, pitch)), 0f));
        }
    }

    /** Stops a loop started with {@link #startLoop}. */
    public void stopLoop(SoundId id) {
        Long loopId = loops.remove(id);
        if (loopId != null && enabled) {
            Sound s = sounds.get(id);
            if (s != null) {
                s.stop(loopId);
            }
        }
    }

    /** Starts the low-volume wind ambience loop. */
    public void startAmbience() {
        if (!enabled || ambienceLoopId >= 0) {
            return;
        }
        Sound wind = sounds.get(SoundId.AMBIENCE_WIND);
        if (wind != null) {
            ambienceLoopId = wind.loop(muted ? 0f : 0.22f * masterVolume, 1f, 0f);
        }
    }

    public void stopAmbience() {
        if (ambienceLoopId >= 0 && enabled) {
            Sound wind = sounds.get(SoundId.AMBIENCE_WIND);
            if (wind != null) {
                wind.stop(ambienceLoopId);
            }
        }
        ambienceLoopId = -1;
    }

    @Override
    public void dispose() {
        stopAmbience();
        loops.clear();
        for (Sound s : sounds.values()) {
            s.dispose();
        }
        sounds.clear();
    }
}
