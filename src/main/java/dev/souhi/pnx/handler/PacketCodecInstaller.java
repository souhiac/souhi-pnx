package dev.souhi.pnx.handler;

import dev.souhi.pnx.protocol.PacketCodecRegistry;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.powernukkitx.Player;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.player.PlayerLoginEvent;

/** Installs the extended Bedrock codec before PNX sends StartGame. */
public final class PacketCodecInstaller implements Listener {
    private final PacketCodecRegistry registry;

    public PacketCodecInstaller(PacketCodecRegistry registry) {
        this.registry = registry;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerLogin(PlayerLoginEvent event) {
        Player player = event.getPlayer();
        BedrockCodec current = player.getSession().getCodec();
        BedrockCodecHelper helper = player.getSession().getPeer().getCodecHelper();
        if (current == null || helper == null) {
            event.setKickMessage("SouhiPNX could not attach the native Bedrock codec.");
            event.setCancelled(true);
            return;
        }
        player.getSession().setCodec(registry.extend(current, helper));
    }
}
