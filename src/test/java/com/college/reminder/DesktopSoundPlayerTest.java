package com.college.reminder;

import com.college.reminder.util.DesktopSoundPlayer;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertTrue;

class DesktopSoundPlayerTest {

    @Test
    void generatesNonSilentPcmChimeBuffer() throws Exception {
        Method synth = DesktopSoundPlayer.class.getDeclaredMethod(
                "synthesizeChimePcm", double[].class, int.class, int.class, double.class
        );
        synth.setAccessible(true);
        byte[] pcm = (byte[]) synth.invoke(null, new double[]{523.25, 659.25}, 120, 20, 0.45);
        assertTrue(pcm.length > 0);

        boolean hasNonZeroSample = false;
        for (byte b : pcm) {
            if (b != 0) {
                hasNonZeroSample = true;
                break;
            }
        }
        assertTrue(hasNonZeroSample, "PCM chime buffer should contain audible non-zero samples");
    }
}
