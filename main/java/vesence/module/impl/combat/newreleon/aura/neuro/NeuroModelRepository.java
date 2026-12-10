package vesence.module.impl.combat.newreleon.aura.neuro;

import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Loads the bundled Phobia-compatible neural rotation model once per client session. */
public final class NeuroModelRepository {
    private static NeuralRotationModel cached;
    private static boolean attempted;

    private NeuroModelRepository() {}

    public static synchronized NeuralRotationModel get() {
        if (attempted) return cached;
        attempted = true;
        try (InputStream stream = NeuroModelRepository.class.getClassLoader()
                .getResourceAsStream("assets/vesence/neuro/default.json")) {
            if (stream != null) {
                cached = new NeuralRotationModel(JsonParser.parseReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject());
            }
        } catch (Exception ignored) {
            cached = null;
        }
        return cached;
    }
}
