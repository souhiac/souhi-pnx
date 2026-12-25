package dev.souhi.pnx.session;

import static org.junit.jupiter.api.Assertions.*;

import dev.souhi.pnx.protocol.PermissionPacket;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

class CommandPermissionsTest {
    @Test
    void adminDoesNotOverrideExplicitDenials() {
        var state = new CommandPermissions();
        var permissions =
                state.update(
                        UUID.randomUUID(),
                        List.of("souhi.command", "souhi.admin", "souhi.logs"),
                        "souhi.admin"::equals,
                        "souhi.logs"::equals);
        assertEquals(List.of("souhi.command", "souhi.admin"), permissions.permissions);
    }

    @Test
    void publishesEffectiveGrantsAndRevokesOnDeop() throws Exception {
        try (var stream = getClass().getResourceAsStream("/plugin.yml")) {
            Map<String, Object> plugin = new Yaml().load(stream);
            Map<?, ?> permissions = (Map<?, ?>) plugin.get("permissions");
            var names =
                    permissions.entrySet().stream()
                            .filter(
                                    entry ->
                                            "op"
                                                    .equals(
                                                            ((Map<?, ?>) entry.getValue())
                                                                    .get("default")))
                            .map(entry -> entry.getKey().toString())
                            .toList();
            assertEquals(9, names.size());
            assertTrue(names.contains("souhi.command"));
            assertTrue(names.contains("souhi.alerts"));
            assertFalse(names.contains("*"));
            assertFalse(names.contains("souhi.backend"));
            var id = UUID.randomUUID();
            var state = new CommandPermissions();
            var op = state.update(id, names, name -> true, name -> false);
            assertEquals(id.toString(), op.uuid);
            assertEquals(PermissionPacket.PermissionType.UPDATE, op.type);
            assertEquals(names, op.permissions);
            assertNotNull(state.update(id, names, name -> true, name -> false));
            state.sent(op);
            assertNull(state.update(id, names, name -> true, name -> false));
            var revoked = state.update(id, names, name -> false, name -> false);
            assertTrue(revoked.permissions.isEmpty());
            state.sent(revoked);
            assertEquals(
                    List.of("souhi.command"),
                    state.update(id, names, "souhi.command"::equals, name -> false).permissions);
            assertEquals(names, state.update(id, names, name -> true, name -> false).permissions);
        }
    }
}
