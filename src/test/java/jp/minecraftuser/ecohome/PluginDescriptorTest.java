package jp.minecraftuser.ecohome;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStream;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.Test;

/** 配布されるplugin.ymlの依存関係とコマンド定義を検証する。 */
class PluginDescriptorTest {
    /** 全コマンドの権限名と既定権限、およびプラグイン依存を確認する。 */
    @Test
    void declaresEveryCommandAndPermission() throws Exception {
        try (InputStream input = getClass().getResourceAsStream("/plugin.yml")) {
            assertNotNull(input);
            PluginDescriptionFile description = new PluginDescriptionFile(input);
            assertTrue(description.getDepend().contains("EcoFramework"));
            assertTrue(description.getSoftDepend().contains("EcoMQTTServerLog"));
            for (String name : new String[]{"sethome", "home", "delhome", "infohome", "setplhome",
                    "plhome", "delplhome", "infoplhome"}) {
                assertEquals("ecohome." + name, description.getCommands().get(name).get("permission"));
                PermissionDefault expected = name.contains("plhome") ? PermissionDefault.OP : PermissionDefault.TRUE;
                assertTrue(description.getPermissions().stream().anyMatch(p -> p.getName().equals("ecohome." + name)
                        && p.getDefault() == expected));
            }
            for (String permission : new String[]{
                    "ecohome.limit.total.1", "ecohome.limit.total.2", "ecohome.limit.total.3",
                    "ecohome.limit.total.5", "ecohome.limit.total.10", "ecohome.limit.total.20",
                    "ecohome.limit.world.1", "ecohome.limit.world.2", "ecohome.limit.world.3",
                    "ecohome.limit.world.5", "ecohome.limit.world.10", "ecohome.limit.world.20"}) {
                assertTrue(description.getPermissions().stream().anyMatch(p -> p.getName().equals(permission)
                        && p.getDefault() == PermissionDefault.FALSE), "Expected disabled permission: " + permission);
            }
        }
    }
}
