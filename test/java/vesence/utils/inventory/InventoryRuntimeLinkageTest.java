package vesence.utils.inventory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

final class InventoryRuntimeLinkageTest {
    @Test
    void shulkerCacheRequiredByInventoryMixinsIsPackaged() {
        ClassLoader loader = InventoryRuntimeLinkageTest.class.getClassLoader();

        assertNotNull(loader.getResource(
                "vesence/utils/inventory/ShulkerContentsCache.class"));
        assertNotNull(loader.getResource(
                "vesence/utils/inventory/ContainerTransfer.class"));
    }
}
