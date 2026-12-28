package jp.minecraftuser.ecohome.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;
import jp.minecraftuser.ecoframework.PluginFrame;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** EcoHome設定の読み込みと既定値の補完を検証する。 */
class EcoHomeConfigTest {
    @TempDir Path temp;

    /** 既存値を保持し、未設定のDB種別に既定値が使われることを確認する。 */
    @Test
    void fillsNewDatabaseSettingsWithoutReplacingExistingValues() throws Exception {
        Files.writeString(temp.resolve("config.yml"), "database:\n  file: old.db\nlimits:\n  total: 4\n  per-world: 2\n", StandardCharsets.UTF_8);
        PluginFrame plugin = mock(PluginFrame.class);
        when(plugin.getDataFolder()).thenReturn(temp.toFile());
        when(plugin.getLogger()).thenReturn(Logger.getLogger("EcoHomeTest"));
        when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        when(plugin.getResource("config.yml")).thenAnswer(call -> getClass().getResourceAsStream("/config.yml"));
        EcoHomeConfig config = new EcoHomeConfig(plugin);
        config.registerString("database.type");
        config.registerString("database.file");
        config.registerInt("limits.total");
        assertEquals("sqlite", config.getString("database.type"));
        assertEquals("old.db", config.getString("database.file"));
        assertEquals(4, config.getInt("limits.total"));
    }
}
