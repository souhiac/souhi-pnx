package dev.souhi.pnx.session;

import dev.souhi.pnx.protocol.PermissionPacket;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

final class CommandPermissions {
    private List<String> lastGrants;

    PermissionPacket update(
            UUID playerId,
            List<String> names,
            Predicate<String> hasPermission,
            Predicate<String> isSet) {
        boolean admin = hasPermission.test("souhi.admin");
        List<String> grants =
                names.stream()
                        .filter(name -> hasPermission.test(name) || (admin && !isSet.test(name)))
                        .toList();
        if (grants.equals(lastGrants)) return null;

        PermissionPacket packet = new PermissionPacket();
        packet.uuid = playerId.toString();
        packet.permissions.addAll(grants);
        return packet;
    }

    void sent(PermissionPacket update) {
        lastGrants = List.copyOf(update.permissions);
    }
}
