package dev.souhi.pnx;

import dev.souhi.pnx.handler.ActionProcessor;
import dev.souhi.pnx.handler.InternalPacketHandler;
import dev.souhi.pnx.handler.PacketCodecInstaller;
import dev.souhi.pnx.handler.ResyncProcessor;
import dev.souhi.pnx.handler.WorldTransitionManager;
import dev.souhi.pnx.protocol.PacketCodecRegistry;
import dev.souhi.pnx.session.BackendSession;
import dev.souhi.pnx.session.SessionRegistry;
import org.powernukkitx.Player;
import org.powernukkitx.event.Listener;
import org.powernukkitx.plugin.PluginBase;

/** Souhi backend plugin for PowerNukkitX. */
public final class SouhiPnxPlugin extends PluginBase {
    private SessionRegistry sessions;
    private ResyncProcessor resync;

    @Override
    public void onEnable() {
        sessions = new SessionRegistry();
        resync = new ResyncProcessor();
        PacketCodecRegistry codecRegistry = new PacketCodecRegistry();
        WorldTransitionManager transitions = new WorldTransitionManager(this, sessions);
        register(new PacketCodecInstaller(codecRegistry));
        register(transitions);
        register(
                new InternalPacketHandler(
                        this, sessions, new ActionProcessor(this, sessions), resync, transitions));
        getServer().getScheduler().scheduleRepeatingTask(this, this::publishSnapshots, 1);
        getLogger().info("SouhiPNX enabled for PowerNukkitX 3.0.6.");
    }

    @Override
    public void onDisable() {
        if (sessions == null) return;
        for (Player player : getServer().getOnlinePlayers().values()) sessions.remove(player);
    }

    private void register(Listener listener) {
        getServer().getPluginManager().registerEvents(listener, this);
    }

    private void publishSnapshots() {
        for (Player player : getServer().getOnlinePlayers().values()) {
            BackendSession session = sessions.get(player);
            if (session != null) resync.publishSnapshot(player, session);
        }
    }
}
