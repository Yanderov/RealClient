package vesence.utils.phobia.lifecycle;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

public final class ExecutorShutdown {

    private ExecutorShutdown() {
    }

    public static void stop(ExecutorService executorService, long var1) {
        if (!executorService.isShutdown()) {
            executorService.shutdown();
            Thread.ofPlatform().daemon().name("Phobia executor shutdown").start(() -> {
                try {
                    if (!executorService.awaitTermination(var1, TimeUnit.MILLISECONDS)) {
                        executorService.shutdownNow();
                    }
                } catch (InterruptedException failure) {
                    executorService.shutdownNow();
                    Thread.currentThread().interrupt();
                }
            });
        }
    }
}
