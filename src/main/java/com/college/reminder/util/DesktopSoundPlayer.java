package com.college.reminder.util;

import com.college.reminder.model.PriorityLevel;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import java.awt.Toolkit;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Plays a synthesized PCM reminder chime on the host laptop/desktop speakers
 * using javax.sound.sampled on a serialized audio worker, with automatic
 * fallback to AWT Toolkit.beep() so every button press or reminder trigger
 * plays reliably.
 */
public final class DesktopSoundPlayer {

    private static final float SAMPLE_RATE = 44100.0f;
    private static final AtomicLong TRIGGER_COUNTER = new AtomicLong(0);

    // Single-thread executor serializes playback requests so rapid button presses
    // never fight over the Windows audio output line.
    private static final ExecutorService AUDIO_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "desktop-audio-worker");
        t.setDaemon(true);
        return t;
    });

    public record PlaybackResult(long triggerId, boolean played, String method, String detail) {
    }

    private DesktopSoundPlayer() {
    }

    /**
     * Queues a reminder chime asynchronously and logs both request receipt and completion.
     */
    public static long playReminderChimeAsync(PriorityLevel priority, String sourceLabel) {
        return playReminderChimeAsync(priority, sourceLabel, null);
    }

    public static long playReminderChimeAsync(
            PriorityLevel priority,
            String sourceLabel,
            Consumer<PlaybackResult> onComplete
    ) {
        long id = TRIGGER_COUNTER.incrementAndGet();
        String origin = (sourceLabel != null && !sourceLabel.isBlank()) ? sourceLabel : "Reminder";
        System.out.printf("[SOUND][#%d] Trigger received from '%s' (priority=%s) — queuing playback%n",
                id, origin, priority);

        AUDIO_EXECUTOR.submit(() -> {
            PlaybackResult result = executePlayback(id, priority);
            System.out.printf("[SOUND][#%d] Completed: played=%s method=%s detail=%s%n",
                    result.triggerId(), result.played(), result.method(), result.detail());
            if (onComplete != null) {
                onComplete.accept(result);
            }
        });
        return id;
    }

    /**
     * Queues and waits for a reminder chime on the serialized audio worker.
     */
    public static PlaybackResult playReminderChimeBlocking(PriorityLevel priority) {
        long id = TRIGGER_COUNTER.incrementAndGet();
        System.out.printf("[SOUND][#%d] Blocking playback requested (priority=%s)%n", id, priority);
        try {
            Future<PlaybackResult> future = AUDIO_EXECUTOR.submit(() -> executePlayback(id, priority));
            PlaybackResult result = future.get();
            System.out.printf("[SOUND][#%d] Completed: played=%s method=%s detail=%s%n",
                    result.triggerId(), result.played(), result.method(), result.detail());
            return result;
        } catch (Exception ex) {
            return new PlaybackResult(id, false, "AUDIO_EXECUTOR_ERROR", ex.getMessage());
        }
    }

    private static PlaybackResult executePlayback(long triggerId, PriorityLevel priority) {
        try {
            double[] notes = switch (priority != null ? priority : PriorityLevel.MEDIUM) {
                case CRITICAL -> new double[]{659.25, 880.00, 1046.50, 880.00, 1046.50};
                case HIGH -> new double[]{587.33, 783.99, 987.77};
                default -> new double[]{523.25, 659.25, 783.99};
            };
            int noteDurationMs = (priority == PriorityLevel.CRITICAL) ? 140 : 170;
            playPcmNotes(notes, noteDurationMs, 35, 0.50);
            return new PlaybackResult(triggerId, true, "JAVAX_SOUND_PCM",
                    "Played " + notes.length + "-note chime (" + priority + ")");
        } catch (Throwable pcmError) {
            try {
                Toolkit.getDefaultToolkit().beep();
                return new PlaybackResult(triggerId, true, "AWT_TOOLKIT_BEEP",
                        "PCM audio failed (" + pcmError.getMessage() + "); used Toolkit.beep() fallback");
            } catch (Throwable toolkitError) {
                return new PlaybackResult(triggerId, false, "AUDIO_UNAVAILABLE",
                        "Audio playback failed: " + toolkitError.getMessage());
            }
        }
    }

    /**
     * Generates 16-bit signed PCM sine-harmonic tone bytes with smooth attack/release
     * envelopes plus a short trailing silence tail so Windows audio lines flush cleanly.
     */
    static byte[] synthesizeChimePcm(double[] frequenciesHz, int noteDurationMs, int gapMs, double volume) {
        int noteSamples = (int) ((noteDurationMs / 1000.0) * SAMPLE_RATE);
        int gapSamples = (int) ((gapMs / 1000.0) * SAMPLE_RATE);
        int tailSilenceSamples = (int) (0.08 * SAMPLE_RATE); // 80ms clean flush tail
        int totalSamples = frequenciesHz.length * (noteSamples + gapSamples) + tailSilenceSamples;
        byte[] buffer = new byte[totalSamples * 2];

        int offset = 0;
        int fadeSamples = Math.max(1, (int) (0.015 * SAMPLE_RATE)); // 15ms anti-pop envelope

        for (double freq : frequenciesHz) {
            for (int i = 0; i < noteSamples; i++) {
                double t = i / SAMPLE_RATE;
                double wave = 0.8 * Math.sin(2.0 * Math.PI * freq * t)
                        + 0.2 * Math.sin(2.0 * Math.PI * (freq * 2.0) * t);

                double env = 1.0;
                if (i < fadeSamples) {
                    env = (double) i / fadeSamples;
                } else if (i > noteSamples - fadeSamples) {
                    env = (double) (noteSamples - i) / fadeSamples;
                }

                short sample = (short) (wave * env * volume * Short.MAX_VALUE);
                buffer[offset++] = (byte) (sample & 0xFF);
                buffer[offset++] = (byte) ((sample >> 8) & 0xFF);
            }
            for (int i = 0; i < gapSamples; i++) {
                buffer[offset++] = 0;
                buffer[offset++] = 0;
            }
        }
        return buffer;
    }

    private static void playPcmNotes(double[] frequenciesHz, int noteDurationMs, int gapMs, double volume)
            throws Exception {
        AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
        DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
        if (!AudioSystem.isLineSupported(info)) {
            throw new IllegalStateException("System audio output line not supported");
        }

        byte[] pcm = synthesizeChimePcm(frequenciesHz, noteDurationMs, gapMs, volume);
        try (SourceDataLine line = (SourceDataLine) AudioSystem.getLine(info)) {
            line.open(format);
            line.start();
            int written = 0;
            while (written < pcm.length) {
                int chunk = line.write(pcm, written, pcm.length - written);
                if (chunk <= 0) {
                    break;
                }
                written += chunk;
            }
            line.drain();
            line.stop();
            line.flush();
        }
    }
}
