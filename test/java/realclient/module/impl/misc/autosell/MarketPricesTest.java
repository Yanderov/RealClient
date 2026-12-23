package realclient.module.impl.misc.autosell;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import realclient.module.impl.misc.autosell.MarketPrices.Strategy;

class MarketPricesTest {
    @BeforeEach
    void reset() {
        MarketPrices.reset();
    }

    @Test
    void parsesNamedListing() {
        var parsed = MarketPrices.parse("Пшеница — 100$");
        assertEquals(1, parsed.size());
        assertEquals(100L, parsed.get(0).price());
        assertEquals("Пшеница", parsed.get(0).name());
    }

    @Test
    void parsesPriceOnlyLineWithoutDigitName() {
        var parsed = MarketPrices.parse("100$");
        assertEquals(1, parsed.size());
        assertEquals(100L, parsed.get(0).price());
    }

    @Test
    void parsesBareRussianPrice() {
        var parsed = MarketPrices.parse("Цена: 250");
        assertEquals(1, parsed.size());
        assertEquals(250L, parsed.get(0).price());
    }

    @Test
    void strategies() {
        List<Long> prices = List.of(100L, 200L, 300L);
        assertEquals(100L, MarketPrices.computeStrategy(prices, Strategy.CHEAPEST));
        assertEquals(200L, MarketPrices.computeStrategy(prices, Strategy.AVG));
        assertEquals(95L, MarketPrices.computeStrategy(prices, Strategy.UNDER));
        assertEquals(-1L, MarketPrices.computeStrategy(List.of(), Strategy.CHEAPEST));
    }

    @Test
    void russianListingMatchesEnglishClientItem() throws Exception {
        var field = MarketPrices.class.getDeclaredField("latest");
        field.setAccessible(true);
        field.set(null, List.of(new MarketPrices.Listing("Морковь", null, 42L)));

        // Client language is English ("Carrot"), the market search is in Russian ("Морковь").
        assertEquals(42L, MarketPrices.priceForItem("Carrot", "Морковь", "carrot", "minecraft:carrot", Strategy.CHEAPEST));
        assertEquals(-1L, MarketPrices.priceForItem("Carrot", null, "carrot", "minecraft:carrot", Strategy.CHEAPEST));
    }

    @Test
    void normalizeNameDropsCountAndUnderscores() {
        assertEquals("wheat seeds", MarketPrices.normalizeName("Wheat_Seeds x64"));
        assertEquals("wheat seeds", MarketPrices.normalizeName("§fWheat Seeds"));
    }

    @Test
    void priceForItemMatchesOnlyItsOwnItem() throws Exception {
        var field = MarketPrices.class.getDeclaredField("latest");
        field.setAccessible(true);
        field.set(null, List.of(
                new MarketPrices.Listing("Wheat Seeds", null, 100L),
                new MarketPrices.Listing("Wheat Seeds x64", null, 80L),
                new MarketPrices.Listing("Stone", null, 5L),
                new MarketPrices.Listing("Камень", "stone", 7L)));

        // Count suffix is stripped, cheapest of the item's own listings wins.
        assertEquals(80L, MarketPrices.priceForItem("Wheat Seeds", "wheat_seeds", "minecraft:wheat_seeds", Strategy.CHEAPEST));
        // Plain wheat must not borrow the wheat_seeds price.
        assertEquals(-1L, MarketPrices.priceForItem("Wheat", "wheat", "minecraft:wheat", Strategy.CHEAPEST));
        // The localized listing matches by registry id path, the plain one by name: both belong to stone.
        assertEquals(5L, MarketPrices.priceForItem("Stone", "stone", "minecraft:stone", Strategy.CHEAPEST));
        assertEquals(6L, MarketPrices.priceForItem("Stone", "stone", "minecraft:stone", Strategy.AVG));
    }
}
