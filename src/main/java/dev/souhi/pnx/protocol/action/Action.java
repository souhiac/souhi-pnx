package dev.souhi.pnx.protocol.action;

import io.netty.buffer.ByteBuf;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;

/** One typed payload carried by an ActionPacket. */
public sealed interface Action
        permits HotbarAction,
                AttackAction,
                InteractEntityAction,
                UseItemAction,
                InteractBlockAction,
                ReleaseItemAction {
    int typeId();

    void encode(ByteBuf b, BedrockCodecHelper h);
}
