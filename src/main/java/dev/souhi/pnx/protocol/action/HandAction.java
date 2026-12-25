package dev.souhi.pnx.protocol.action;

public sealed interface HandAction extends Action
        permits AttackAction,
                InteractEntityAction,
                UseItemAction,
                InteractBlockAction,
                ReleaseItemAction {
    int hotbarSlot();

    Hand hand();
}
