package dev.souhi.pnx;

import dev.souhi.pnx.handler.ActionProcessor;
import dev.souhi.pnx.handler.InternalPacketHandler;
import dev.souhi.pnx.handler.PacketCodecInstaller;
import dev.souhi.pnx.handler.ResyncProcessor;
import dev.souhi.pnx.handler.WorldTransitionManager;
import dev.souhi.pnx.protocol.PacketCodecRegistry;
import dev.souhi.pnx.session.BackendSession;
import dev.souhi.pnx.session.SessionRegistry;
import java.util.List;
import org.powernukkitx.Player;
import org.powernukkitx.event.Listener;
import org.powernukkitx.permission.Permission;
import org.powernukkitx.plugin.PluginBase;

/** Souhi backend plugin for PowerNukkitX. */
public final class SouhiPnxPlugin extends PluginBase {
    private SessionRegistry sessions;
    private WorldTransitionManager transitions;
    private List<String> commandPermissions;

    @Override
    public void onEnable() {
        commandPermissions =
                getDescription().getPermissions().stream()
                        .map(Permission::getName)
                        .filter(name -> !name.equals("souhi.backend"))
                        .toList();
        sessions = new SessionRegistry();
        ResyncProcessor resync = new ResyncProcessor();
        PacketCodecRegistry codecRegistry = new PacketCodecRegistry();
        transitions = new WorldTransitionManager(resync);
        register(new PacketCodecInstaller(codecRegistry));
        ActionProcessor actions = new ActionProcessor(this, sessions);
        register(actions);
        register(new InternalPacketHandler(this, sessions, actions, resync, transitions));
        getServer().getScheduler().scheduleRepeatingTask(this, this::tickSessions, 1);
        getServer().getScheduler().scheduleRepeatingTask(this, this::publishPermissions, 10);
    }

    @Override
    public void onDisable() {
        if (sessions == null) return;
        for (Player player : getServer().getOnlinePlayers().values()) sessions.remove(player);
    }

    private void register(Listener listener) {
        getServer().getPluginManager().registerEvents(listener, this);
    }

    private void publishPermissions() {
        for (Player player : getServer().getOnlinePlayers().values()) {
            BackendSession session = sessions.get(player);
            if (session != null) session.publishPermissions(player, commandPermissions);
        }
    }

    private void tickSessions() {
        for (Player player : getServer().getOnlinePlayers().values()) {
            BackendSession session = sessions.get(player);
            if (session != null) transitions.tick(player, session);
        }
    }
}
