package jp.minecraftuser.ecohome.db;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.UUID;
import java.util.logging.Logger;
import jp.minecraftuser.ecoframework.PluginFrame;
import jp.minecraftuser.ecohome.data.Home;
import jp.minecraftuser.ecohome.db.HomeStore.SaveResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** 指定されたMySQLサーバーを使ってホームストアを検証する。 */
class HomeStoreMySqlTest {
    /** 接続情報が設定された場合に保存・読み出し・上限を確認し、テストデータを削除する。 */
    @Test
    @EnabledIfEnvironmentVariable(named = "ECOHOME_TEST_MYSQL_SERVER", matches = ".+")
    void storesAndReadsHomesThroughFramework() throws Exception {
        String database = System.getenv("ECOHOME_TEST_MYSQL_DATABASE");
        String user = System.getenv("ECOHOME_TEST_MYSQL_USER");
        String password = System.getenv("ECOHOME_TEST_MYSQL_PASSWORD");
        assertNotNull(database, "ECOHOME_TEST_MYSQL_DATABASE is required");
        assertNotNull(user, "ECOHOME_TEST_MYSQL_USER is required");
        assertNotNull(password, "ECOHOME_TEST_MYSQL_PASSWORD is required");
        PluginFrame plugin = mock(PluginFrame.class);
        when(plugin.getLogger()).thenReturn(Logger.getLogger("EcoHomeMySqlTest"));
        UUID player = UUID.randomUUID();
        Home home = new Home("world", 1.234567890123, -64, 3.75, 120.5f, -23.5f);
        try (HomeStore store = new HomeStore(plugin, System.getenv("ECOHOME_TEST_MYSQL_SERVER"),
                user, password, database, "home")) {
            try {
                assertEquals(SaveResult.SAVED, store.save(player, "自宅🏠", home, 1, 1));
                assertEquals(home, store.find(player, "自宅🏠"));
                assertEquals(SaveResult.TOTAL_LIMIT, store.save(player, "other", home, 1, 1));
            } finally {
                // 実DB上に今回生成したプレイヤーのテストデータを残さない。
                try (Connection con = store.connect();
                     PreparedStatement delete = con.prepareStatement("DELETE FROM ecohome_homes WHERE player_uuid=?")) {
                    delete.setString(1, player.toString());
                    delete.executeUpdate();
                    con.commit();
                }
            }
        }
    }
}
