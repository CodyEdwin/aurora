package com.codyedwin.aurora.android;

import android.os.Bundle;
import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.codyedwin.aurora.game.StarfallGame;

/** Android entry point for Starfall: Helios Reach (GLES 3.0, immersive landscape). */
public class Launcher extends AndroidApplication {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AndroidApplicationConfiguration config = new AndroidApplicationConfiguration();
        config.useGL30 = true;
        config.useImmersiveMode = true;
        config.renderUnderCutout = true;
        config.useAccelerometer = false;
        config.useCompass = false;
        config.useGyroscope = false;
        config.disableAudio = true;
        initialize(new StarfallGame(), config);
    }
}
