package dev.souhi.pnx.protocol.action;

import io.netty.buffer.ByteBuf;

public enum Hand {
    MAIN_HAND,
    OFF_HAND;

    void write(ByteBuf b) {
        b.writeByte(
                switch (this) {
                    case MAIN_HAND -> 0;
                    case OFF_HAND -> 1;
                });
    }

    static Hand read(ByteBuf b) {
        return switch (b.readUnsignedByte()) {
            case 0 -> MAIN_HAND;
            case 1 -> OFF_HAND;
            default -> throw new IllegalArgumentException("Unknown Souhi action hand");
        };
    }
}
