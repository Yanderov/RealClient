package realclient.utils.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RealClientPathsTest {
    @Test void explicitRootSupportsIsolatedRuntimeVerification() {
        String old = System.getProperty("realclient.root");
        try {
            Path isolated = Path.of("build", "isolated-realclient-root").toAbsolutePath();
            System.setProperty("realclient.root", isolated.toString());
            assertEquals(isolated.normalize(), RealClientPaths.rootDirectory().toPath().normalize());
            assertEquals(isolated.resolve("configs").normalize(),
                    RealClientPaths.cheatConfigsDirectory().toPath().normalize());
        } finally {
            if (old == null) System.clearProperty("realclient.root");
            else System.setProperty("realclient.root", old);
        }
    }
}
