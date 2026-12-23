package realclient.utils.inventory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

final class InventoryRuntimeLinkageTest {
    @Test
    void shulkerCacheRequiredByInventoryMixinsIsPackaged() {
        ClassLoader loader = InventoryRuntimeLinkageTest.class.getClassLoader();

        assertNotNull(loader.getResource(
                "realclient/utils/inventory/ShulkerContentsCache.class"));
        assertNotNull(loader.getResource(
                "realclient/utils/inventory/ContainerTransfer.class"));
    }
}
