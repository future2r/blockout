package name.ulbricht.blockout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.List;

import org.junit.jupiter.api.Test;

class SpeakerTest {

    @Test
    void everyEffectEndsWithAFullBufferOfSilence() {
        // Leaves only silence in the line buffer, even if a driver keeps looping it
        for (final var effect : Speaker.Effect.values()) {
            final var samples = Speaker.synthesize(effect);
            final var tail = Speaker.BUFFER_FRAMES * 2;
            for (var i = samples.length - tail; i < samples.length; i++) {
                assertEquals(0, samples[i], effect + " byte " + i);
            }
            var sound = false;
            for (var i = 0; i < samples.length - tail; i++) {
                sound |= samples[i] != 0;
            }
            assertTrue(sound, effect + " is silent");
        }
    }

    @Test
    void waitingEffectIsNotQueuedAgain() {
        final var queue = new ArrayDeque<Speaker.Effect>();
        Speaker.enqueue(queue, Speaker.Effect.MENU);
        Speaker.enqueue(queue, Speaker.Effect.HIT);
        Speaker.enqueue(queue, Speaker.Effect.MENU);
        assertEquals(List.of(Speaker.Effect.MENU, Speaker.Effect.HIT), List.copyOf(queue));
    }
}
