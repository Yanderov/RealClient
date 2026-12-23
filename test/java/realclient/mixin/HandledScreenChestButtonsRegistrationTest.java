package realclient.mixin;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class HandledScreenChestButtonsRegistrationTest {
    @Test
    void chestAndInventoryButtonsMixinIsRegistered() throws Exception {
        String json = Files.readString(Path.of("main/resources/realclient.mixins.json"));
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        assertTrue(root.getAsJsonArray("client").asList().stream()
                .anyMatch(value -> "HandledScreenChestButtonsMixin".equals(value.getAsString())));
    }

    @Test
    void sourceKeepsEveryRestoredAction() throws Exception {
        String source = Files.readString(Path.of(
                "main/java/realclient/mixin/HandledScreenChestButtonsMixin.java"));
        for (String action : new String[]{
                "ContainerTransfer.storeAll()", "ContainerTransfer.takeAll()",
                "ContainerTransfer.dropAll()", "ContainerTransfer.dropPlayerInventory()"}) {
            assertTrue(source.contains(action), "Missing restored action: " + action);
        }
        // The old sorter buttons were removed on purpose (replaced by the InventorySort module).
        assertFalse(source.contains("InventorySorter"), "Old sorter must stay deleted");
    }
}
