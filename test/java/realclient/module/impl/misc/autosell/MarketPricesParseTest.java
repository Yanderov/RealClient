package realclient.module.impl.misc.autosell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import realclient.module.impl.misc.autosell.MarketPrices.Kind;
import realclient.module.impl.misc.autosell.MarketPrices.Listing;
import realclient.module.impl.misc.autosell.MarketPrices.Strategy;

/** Screenshot-shaped market stats lore: count line, minimum price, average price. */
class MarketPricesParseTest {

    @Test
    void amountAfterLabelReadsStatsLines() {
        assertEquals(250L, MarketPrices.amountAfterLabel("Минимальная цена: 250"));
        assertEquals(404L, MarketPrices.amountAfterLabel("Средняя цена: 404"));
        assertEquals(68496L, MarketPrices.amountAfterLabel("Количество предметов на маркете: 68,496"));
        assertEquals(1250L, MarketPrices.amountAfterLabel("Минимальная цена: 1 250"));
        assertEquals(1250L, MarketPrices.amountAfterLabel("Минимальная цена: 1 250"));
        assertEquals(250L, MarketPrices.amountAfterLabel("§7Минимальная цена: §6250"));
    }

    @Test
    void statsKindsFeedTheirOwnStrategies() {
        List<Listing> listings = List.of(
                new Listing("Морковь", "carrot", 250L, Kind.MIN),
                new Listing("Морковь", "carrot", 404L, Kind.AVG));
        assertEquals(250L, MarketPrices.selectPrice(listings, Strategy.CHEAPEST));
        assertEquals(404L, MarketPrices.selectPrice(listings, Strategy.AVG));
        assertEquals(238L, MarketPrices.selectPrice(listings, Strategy.UNDER));
    }

    @Test
    void lotListingsKeepPreviousStrategyBehaviour() {
        List<Listing> listings = List.of(
                new Listing("Морковь", "carrot", 300L),
                new Listing("Морковь", "carrot", 200L));
        assertEquals(200L, MarketPrices.selectPrice(listings, Strategy.CHEAPEST));
        assertEquals(250L, MarketPrices.selectPrice(listings, Strategy.AVG));
        assertEquals(-1L, MarketPrices.selectPrice(List.of(), Strategy.CHEAPEST));
    }

    @Test
    void chatStatsLinesParseByKind() {
        List<Listing> min = MarketPrices.parse("Минимальная цена: 250");
        assertEquals(1, min.size());
        assertEquals(Kind.MIN, min.get(0).kind());
        assertEquals(250L, min.get(0).price());

        List<Listing> avg = MarketPrices.parse("Средняя цена: 404");
        assertEquals(1, avg.size());
        assertEquals(Kind.AVG, avg.get(0).kind());
        assertEquals(404L, avg.get(0).price());
        assertTrue(avg.get(0).price() > 0L);
    }

    @Test
    void chatLotLinesStillParse() {
        List<Listing> parsed = MarketPrices.parse("Морковь — 250$");
        assertEquals(1, parsed.size());
        assertEquals(Kind.LOT, parsed.get(0).kind());
        assertEquals(250L, parsed.get(0).price());
    }
}
