package name.ulbricht.blockout;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;

/// Runs work on the JavaFX application thread. The toolkit uses the headless platform of JavaFX, so
/// no window ever appears and no display is needed.
final class FxThread {

    /// A step of work that may throw.
    @FunctionalInterface
    interface Work {

        /// Does the work.
        ///
        /// @throws Exception if the work fails
        void run() throws Exception;
    }

    static {
        System.setProperty("glass.platform", "Headless");
        Platform.startup(() -> { });
        Platform.setImplicitExit(false);
    }

    private FxThread() {
    }

    /// Runs the work and waits for it.
    static void run(final Work work) throws Exception {
        final var done = new CompletableFuture<Void>();
        Platform.runLater(() -> {
            try {
                work.run();
                done.complete(null);
            } catch (final Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }
}
