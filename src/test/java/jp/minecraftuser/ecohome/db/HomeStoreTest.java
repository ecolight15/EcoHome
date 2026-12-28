package jp.minecraftuser.ecohome.db;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import jp.minecraftuser.ecoframework.PluginFrame;
import jp.minecraftuser.ecohome.data.Home;
import jp.minecraftuser.ecohome.db.HomeStore.HomeStatus;
import jp.minecraftuser.ecohome.db.HomeStore.SaveResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** SQLiteでのホーム保存、読み出し、DB移行を検証する。 */
class HomeStoreTest {
    @TempDir Path temp;

    /** 一時ディレクトリー内のSQLite DBをストアとして開く。 */
    private HomeStore open(String name) throws Exception {
        PluginFrame plugin = mock(PluginFrame.class);
        when(plugin.getDataFolder()).thenReturn(temp.toFile());
        when(plugin.getLogger()).thenReturn(Logger.getLogger("EcoHomeTest"));
        return new HomeStore(plugin, name, "home");
    }

    /** 旧形式のホームを保持したまま設定バージョンを移行できることを確認する。 */
    @Test
    void migratesExistingDatabaseWithoutLosingHomes() throws Exception {
        UUID player = UUID.randomUUID();
        Home home = new Home("world", 12.25, 65.5, -12.75, 12.5f, -4.25f);
        try (Connection con = DriverManager.getConnection("jdbc:sqlite:" + temp.resolve("legacy.db"));
             Statement statement = con.createStatement()) {
            statement.execute("CREATE TABLE ecohome_homes (player_uuid VARCHAR(36) NOT NULL, home_name VARCHAR(32) NOT NULL, "
                    + "world VARCHAR(255) NOT NULL, x DOUBLE NOT NULL, y DOUBLE NOT NULL, z DOUBLE NOT NULL, "
                    + "yaw REAL NOT NULL, pitch REAL NOT NULL, PRIMARY KEY(player_uuid, home_name))");
            try (PreparedStatement insert = con.prepareStatement("INSERT INTO ecohome_homes VALUES(?,?,?,?,?,?,?,?)")) {
                insert.setString(1, player.toString());
                insert.setString(2, "自宅");
                insert.setString(3, home.world());
                insert.setDouble(4, home.x());
                insert.setDouble(5, home.y());
                insert.setDouble(6, home.z());
                insert.setFloat(7, home.yaw());
                insert.setFloat(8, home.pitch());
                insert.executeUpdate();
            }
        }
        try (HomeStore store = open("legacy.db")) {
            assertEquals(home, store.find(player, "自宅"));
            try (Connection con = store.connect()) {
                assertEquals(2, store.getSettingsVersion(con));
            }
        }
        try (HomeStore store = open("legacy.db")) {
            assertEquals(home, store.find(player, "自宅"));
        }
    }

    /** プレイヤーとホーム名ごとに保存され、再接続後も読み出せることを確認する。 */
    @Test
    void persistsSeparateHomesAndPlayers() throws Exception {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Home home = new Home("world", 1.25, -64, 3.75, 120.5f, -23.5f);
        try (HomeStore repository = open("homes.db")) {
            assertEquals(SaveResult.SAVED, repository.save(a, "", home, 2, 2));
            assertEquals(SaveResult.SAVED, repository.save(a, "second", home, 2, 2));
            assertEquals(SaveResult.SAVED, repository.save(b, "", home, 1, 1));
        }
        try (HomeStore repository = open("homes.db")) {
            assertEquals(home, repository.find(a, ""));
            assertEquals(home, repository.find(a, "second"));
            assertEquals(home, repository.find(b, ""));
            assertNull(repository.find(b, "second"));
            assertEquals(new HomeStatus(home, 2, 2), repository.getHomeStatus(a, "", "world"));
            assertEquals(new HomeStatus(null, 2, 0), repository.getHomeStatus(a, "missing", "nether"));
            assertEquals(Map.of(a, List.of("", "second"), b, List.of("")), repository.getAllHomeNames());
            assertTrue(repository.delete(a, "second"));
            assertFalse(repository.delete(a, "second"));
            assertNull(repository.find(a, "second"));
            assertTrue(repository.delete(b, ""));
            assertEquals(Map.of(a, List.of("")), repository.getAllHomeNames());
        }
    }

    /** 総数・ワールド別の上限と、件数が増えない上書きの扱いを確認する。 */
    @Test
    void checksBothLimitsAndAllowsOnlyNonIncreasingOverwrites() throws Exception {
        try (HomeStore repository = open("limits.db")) {
            UUID player = UUID.randomUUID();
            Home world = new Home("world", 1, 2, 3, 0, 0);
            Home nether = new Home("nether", 4, 5, 6, 90, 45);
            assertEquals(SaveResult.TOTAL_LIMIT, repository.save(player, "", world, 0, 5));
            assertEquals(SaveResult.WORLD_LIMIT, repository.save(player, "", world, 5, 0));
            assertEquals(SaveResult.SAVED, repository.save(player, "", world, 2, 1));
            assertEquals(SaveResult.WORLD_LIMIT, repository.save(player, "other", world, 2, 1));
            assertEquals(SaveResult.SAVED, repository.save(player, "other", nether, 2, 1));
            assertEquals(SaveResult.TOTAL_LIMIT, repository.save(player, "third", nether, 2, 5));
            assertEquals(SaveResult.SAVED, repository.save(player, "", world, 0, 0));
            assertEquals(SaveResult.WORLD_LIMIT, repository.save(player, "", nether, 2, 1));
            assertEquals(world, repository.find(player, ""));
            assertEquals(SaveResult.SAVED, repository.save(player, "", nether, 2, 2));
            assertEquals(nether, repository.find(player, ""));
        }
    }
}


