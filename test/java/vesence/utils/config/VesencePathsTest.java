package vesence.utils.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VesencePathsTest {
    @Test void explicitRootSupportsIsolatedRuntimeVerification() {
        String old = System.getProperty("vesence.root");
        try {
            Path isolated = Path.of("build", "isolated-vesence-root").toAbsolutePath();
            System.setProperty("vesence.root", isolated.toString());
            assertEquals(isolated.normalize(), VesencePaths.rootDirectory().toPath().normalize());
            assertEquals(isolated.resolve("configs").normalize(),
                    VesencePaths.cheatConfigsDirectory().toPath().normalize());
        } finally {
            if (old == null) System.clearProperty("vesence.root");
            else System.setProperty("vesence.root", old);
        }
    }
}
