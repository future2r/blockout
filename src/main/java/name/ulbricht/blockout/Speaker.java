package name.ulbricht.blockout;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Queue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;

/// PC speaker style square wave sounds, synthesized at runtime and played one after the
/// other on a background thread.
final class Speaker {

    enum Effect {
        // Pairs of frequency (Hz, 0 = pause) and duration (ms)
        HIT(140, 35, 0, 10, 100, 45),
        LAYER(523, 45, 659, 45, 784, 45, 1047, 90),
        EMPTY_PIT(523, 50, 659, 50, 784, 50, 1047, 50, 784, 50, 1047, 50, 1319, 50, 1568, 220),
        LEVEL_UP(784, 90, 0, 30, 1047, 90, 0, 30, 1319, 160),
        GAME_OVER(392, 140, 330, 140, 262, 140, 196, 320),
        MENU(1200, 12),
        WELL_DONE(523, 110, 659, 110, 784, 110, 0, 40, 1047, 300);

        private final int[] notes;

        Effect(final int... notes) {
            this.notes = notes;
        }

        int[] notes() {
            return this.notes;
        }
    }

    private static final float RATE = 22050;
    private static final short AMPLITUDE = 7000;
    /// Line buffer and trailing silence: 100 ms.
    static final int BUFFER_FRAMES = (int) RATE / 10;

    private final BlockingQueue<Effect> queue = new LinkedBlockingQueue<>();
    private volatile boolean enabled;

    Speaker(final boolean enabled) {
        this.enabled = enabled;
        Thread.ofPlatform().name("speaker").daemon().start(this::run);
    }

    void setEnabled(final boolean enabled) {
        this.enabled = enabled;
        if (!enabled) {
            this.queue.clear();
        }
    }

    void play(final Effect effect) {
        if (this.enabled) {
            enqueue(this.queue, effect);
        }
    }

    /// Adds an effect unless it is already waiting: a held key requests effects faster than they
    /// can be played, and the sounds must not lag behind.
    static void enqueue(final Queue<Effect> queue, final Effect effect) {
        if (!queue.contains(effect)) {
            queue.offer(effect);
        }
    }

    void play(final Game.Sound sound) {
        play(switch (sound) {
            case HIT -> Effect.HIT;
            case LAYER -> Effect.LAYER;
            case EMPTY_PIT -> Effect.EMPTY_PIT;
            case LEVEL_UP -> Effect.LEVEL_UP;
            case GAME_OVER -> Effect.GAME_OVER;
        });
    }

    private void run() {
        final var format = new AudioFormat(RATE, 16, 1, true, false);
        try (var line = AudioSystem.getSourceDataLine(format)) {
            line.open(format, BUFFER_FRAMES * 2);
            while (true) {
                final var samples = synthesize(this.queue.take());
                if (!this.enabled) {
                    continue;
                }
                // Run the line only while there is something to play: a started line that runs
                // dry replays stale buffer contents on DirectSound, every 2 s for as long as it runs
                line.start();
                line.write(samples, 0, samples.length);
                line.drain();
                line.stop();
            }
        } catch (final LineUnavailableException | IllegalArgumentException e) {
            System.err.println("No sound: " + e.getMessage());
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }
    }

    /// 16 bit little endian samples of the effect, followed by one buffer of silence so the
    /// line buffer holds nothing but silence once the effect has been played.
    static byte[] synthesize(final Effect effect) {
        final var notes = effect.notes();
        var frames = BUFFER_FRAMES;
        for (var i = 0; i < notes.length; i += 2) {
            frames += frames(notes[i + 1]);
        }
        final var samples = ByteBuffer.allocate(frames * Short.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        for (var i = 0; i < notes.length; i += 2) {
            addNote(samples, notes[i], frames(notes[i + 1]));
        }
        return samples.array();
    }

    private static int frames(final int milliseconds) {
        return (int) (RATE * milliseconds / 1000);
    }

    /// Adds a square wave, or a pause if the frequency is 0. The first half of every period is high,
    /// the second half low.
    private static void addNote(final ByteBuffer samples, final int frequency, final int frames) {
        if (frequency == 0) {
            // A pause: the new buffer holds nothing but silence
            samples.position(samples.position() + frames * Short.BYTES);
            return;
        }
        final double period = RATE / frequency;
        for (var i = 0; i < frames; i++) {
            final var high = i % period < period / 2;
            samples.putShort(high ? AMPLITUDE : (short) -AMPLITUDE);
        }
    }
}
