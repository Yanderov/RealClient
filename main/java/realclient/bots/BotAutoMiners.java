package realclient.bots;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import realclient.bots.mine.BotMiner;
import realclient.bots.mine.BotRejoin;
import realclient.module.impl.player.Bots;

/** One mining engine per bot while "AutoMine у ботов" is on. */
public final class BotAutoMiners {
    private static final Map<String, BotMiner> MINERS = new HashMap<>();

    private BotAutoMiners() {
    }

    static void tick(BotManager manager) {
        if (!Bots.autoMine()) {
            if (!MINERS.isEmpty()) stopAll(manager);
            return;
        }
        MINERS.keySet().removeIf(name -> manager.find(name) == null);
        for (BotSession session : manager.bots()) {
            if (!session.isInWorld()) continue;
            BotMiner miner = MINERS.computeIfAbsent(session.name(), name -> new BotMiner(new BotRejoin()));
            if (!miner.finished()) {
                manager.run(session, miner::tick);
                report(session.name(), miner);
            }
        }
    }

    /** Per-frame rotation of the engine that drives the bot on screen. */
    public static void frame() {
        if (MINERS.isEmpty() || !Bots.autoMine()) return;
        BotManager manager = BotManager.get();
        BotSession view = manager.view();
        if (view == manager.main()) return;
        BotMiner miner = MINERS.get(view.name());
        if (miner != null && !miner.finished()) miner.frame();
    }

    private static void stopAll(BotManager manager) {
        Iterator<Map.Entry<String, BotMiner>> iterator = MINERS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, BotMiner> entry = iterator.next();
            BotSession session = manager.find(entry.getKey());
            if (session != null && session.isInWorld()) manager.run(session, entry.getValue()::stop);
            report(entry.getKey(), entry.getValue());
            iterator.remove();
        }
    }

    private static void report(String name, BotMiner miner) {
        for (String message : miner.drainMessages()) BotManager.notice("[AutoMine] §f" + name + "§7: " + message);
    }
}
