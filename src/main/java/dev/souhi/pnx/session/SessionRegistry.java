package dev.souhi.pnx.session;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.powernukkitx.Player;

/** Looks up per-player state without coupling it to PNX packet handlers. */
public final class SessionRegistry {
    private final Map<UUID, BackendSession> sessions = new ConcurrentHashMap<>();

    public BackendSession getOrCreate(Player player) {
        return sessions.computeIfAbsent(
                player.getUniqueId(), ignored -> new BackendSession(player));
    }

    public BackendSession get(Player player) {
        return sessions.get(player.getUniqueId());
    }

    public void remove(Player player) {
        BackendSession session = sessions.remove(player.getUniqueId());
        if (session != null) session.clear(player);
    }

    public Iterable<BackendSession> values() {
        return sessions.values();
    }
}
