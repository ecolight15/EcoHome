package jp.minecraftuser.ecohome.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import jp.minecraftuser.ecoframework.DatabaseFrame;
import jp.minecraftuser.ecoframework.PluginFrame;
import jp.minecraftuser.ecohome.data.Home;

/**
 * プレイヤーのホームをSQLiteまたはMySQLに保存するDBストア。
 */
public final class HomeStore extends DatabaseFrame implements AutoCloseable {
    /**
     * ホーム情報画面に表示する位置と所有者のホーム件数。
     *
     * @param home 指定名のホーム。登録されていない場合はnull
     * @param totalHomes 全ワールドのホーム数
     * @param worldHomes 指定ワールドのホーム数
     */
    public record HomeStatus(Home home, int totalHomes, int worldHomes) { }

    /**
     * 保存の成否と、保存を妨げた上限の種類。
     */
    public enum SaveResult {
        /** ホームを保存した。 */
        SAVED,
        /** プレイヤーの全ワールド合計の上限に達した。 */
        TOTAL_LIMIT,
        /** 保存先ワールドの上限に達した。 */
        WORLD_LIMIT
    }

    /**
     * プラグインのデータフォルダーを基準とするSQLiteストアを開く。
     *
     * @param plugin DBを所有するプラグイン
     * @param file データフォルダーからのDBファイルのパス
     * @param name EcoFrameworkに登録するDB名
     * @throws ClassNotFoundException JDBCドライバーが見つからない場合
     * @throws SQLException DB接続または初期化に失敗した場合
     */
    public HomeStore(PluginFrame plugin, String file, String name) throws ClassNotFoundException, SQLException {
        super(plugin, file, name);
    }

    /**
     * 指定された接続情報でMySQLストアを開く。
     *
     * @param plugin DBを所有するプラグイン
     * @param server MySQLサーバーの接続先
     * @param user 接続ユーザー名
     * @param password 接続パスワード
     * @param database データベース名
     * @param name EcoFrameworkに登録するDB名
     * @throws ClassNotFoundException JDBCドライバーが見つからない場合
     * @throws SQLException DB接続または初期化に失敗した場合
     */
    public HomeStore(PluginFrame plugin, String server, String user, String password, String database, String name)
            throws ClassNotFoundException, SQLException {
        super(plugin, server, user, password, database, name);
    }

    /**
     * 既存データを保持しつつホームテーブルとDBバージョンを準備する。
     *
     * @param con 移行に使用するDB接続
     * @throws SQLException 未対応のDBバージョンまたは移行失敗の場合
     */
    @Override
    protected void migrationData(Connection con) throws SQLException {
        if (dbversion > 2) throw new SQLException("未対応のDBバージョン: " + dbversion);
        // 旧DBにはホームテーブルだけが存在する場合がある。MySQLではUnicodeと大小文字を保持する。
        String suffix = con.getMetaData().getDatabaseProductName().toLowerCase(java.util.Locale.ROOT).contains("mysql")
                ? " CHARACTER SET utf8mb4 COLLATE utf8mb4_bin" : "";
        try (Statement statement = con.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS ecohome_homes ("
                    + "player_uuid VARCHAR(36) NOT NULL, home_name VARCHAR(32) NOT NULL, "
                    + "world VARCHAR(255) NOT NULL, x DOUBLE NOT NULL, y DOUBLE NOT NULL, "
                    + "z DOUBLE NOT NULL, yaw DOUBLE NOT NULL, pitch DOUBLE NOT NULL, "
                    + "PRIMARY KEY (player_uuid, home_name))" + suffix);
        }
        if (dbversion == 1) updateSettingsVersion(con);
    }

    /**
     * プレイヤーと名前に一致するホームを検索する。
     *
     * @param player 所有者のUUID
     * @param name ホーム名
     * @return 一致するホーム。存在しない場合はnull
     * @throws SQLException 接続または検索に失敗した場合
     */
    public Home find(UUID player, String name) throws SQLException {
        try (Connection con = connect()) {
            return find(con, player, name);
        }
    }

    /**
     * 指定接続内でホームを検索し、保存処理中にも同じ接続を再利用する。
     *
     * @param con 検索に使用するDB接続
     * @param player 所有者のUUID
     * @param name ホーム名
     * @return 一致するホーム。存在しない場合はnull
     * @throws SQLException 検索に失敗した場合
     */
    private Home find(Connection con, UUID player, String name) throws SQLException {
        try (PreparedStatement query = con.prepareStatement(
                "SELECT world,x,y,z,yaw,pitch FROM ecohome_homes WHERE player_uuid=? AND home_name=?")) {
            query.setString(1, player.toString());
            query.setString(2, name);
            try (ResultSet rs = query.executeQuery()) {
                return rs.next() ? new Home(rs.getString(1), rs.getDouble(2), rs.getDouble(3),
                        rs.getDouble(4), rs.getFloat(5), rs.getFloat(6)) : null;
            }
        }
    }

    /**
     * 所有ホーム数を数える。worldがnullなら全ワールドを対象にする。
     *
     * @param con 検索に使用するDB接続
     * @param player 所有者のUUID
     * @param world 対象ワールド名。全ワールドを対象とする場合はnull
     * @return 条件に一致するホーム数
     * @throws SQLException 検索に失敗した場合
     */
    private int countHomes(Connection con, UUID player, String world) throws SQLException {
        String sql = "SELECT COUNT(*) FROM ecohome_homes WHERE player_uuid=?";
        if (world != null) sql += " AND world=?";
        try (PreparedStatement query = con.prepareStatement(sql)) {
            query.setString(1, player.toString());
            if (world != null) query.setString(2, world);
            try (ResultSet rs = query.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /**
     * 指定ホームと全ワールド・現在ワールドのホーム件数を同じ接続で取得する。
     *
     * @param player ホーム所有者のUUID
     * @param name 表示するホーム名
     * @param world 件数を調べるワールド名
     * @return ホーム情報と全ワールド・指定ワールドの件数
     * @throws SQLException DB接続または検索に失敗した場合
     */
    public HomeStatus getHomeStatus(UUID player, String name, String world) throws SQLException {
        try (Connection con = connect()) {
            Home home = find(con, player, name);
            int total = countHomes(con, player, null);
            int inWorld = countHomes(con, player, world);
            return new HomeStatus(home, total, inWorld);
        }
    }

    /**
     * 全プレイヤーの設定済みホーム名を取得する。
     * 名前なしホームも空文字列として結果に含める。
     *
     * @return プレイヤーUUIDごとのホーム名一覧
     * @throws SQLException DB接続または検索に失敗した場合
     */
    public Map<UUID, List<String>> getAllHomeNames() throws SQLException {
        Map<UUID, List<String>> namesByPlayer = new HashMap<>();
        try (Connection con = connect();
             PreparedStatement query = con.prepareStatement(
                     "SELECT player_uuid,home_name FROM ecohome_homes ORDER BY player_uuid,home_name");
             ResultSet rs = query.executeQuery()) {
            while (rs.next()) {
                UUID player = UUID.fromString(rs.getString(1));
                namesByPlayer.computeIfAbsent(player, ignored -> new ArrayList<>()).add(rs.getString(2));
            }
        }
        namesByPlayer.replaceAll((player, names) -> {
            names.sort(String.CASE_INSENSITIVE_ORDER);
            return List.copyOf(names);
        });
        return Map.copyOf(namesByPlayer);
    }

    /**
     * 指定プレイヤーのホームを削除する。
     *
     * @param player ホーム所有者のUUID
     * @param name 削除するホーム名。名前なしホームは空文字列
     * @return 対象ホームが存在し、削除された場合はtrue
     * @throws SQLException DB接続または削除に失敗した場合
     */
    public boolean delete(UUID player, String name) throws SQLException {
        try (Connection con = connect()) {
            try (PreparedStatement statement = con.prepareStatement(
                    "DELETE FROM ecohome_homes WHERE player_uuid=? AND home_name=?")) {
                statement.setString(1, player.toString());
                statement.setString(2, name);
                boolean deleted = statement.executeUpdate() > 0;
                con.commit();
                return deleted;
            } catch (SQLException ex) {
                con.rollback();
                throw ex;
            }
        }
    }

    /**
     * 上限を確認してホームを作成または更新する。
     * 総数が増える場合は総上限、保存先ワールドの件数が増える場合はその上限を確認する。
     *
     * @param player 所有者のUUID
     * @param name 保存するホーム名
     * @param home 保存する位置と向き
     * @param totalLimit 所有者の全ワールド合計の上限
     * @param worldLimit 保存先ワールドにおける所有者の上限
     * @return 保存結果または到達した上限の種類
     * @throws SQLException DB操作またはトランザクション処理に失敗した場合
     */
    public SaveResult save(UUID player, String name, Home home, int totalLimit, int worldLimit) throws SQLException {
        try (Connection con = connect()) {
            try {
                Home previous = find(con, player, name);
                // 総数が増える新規作成時だけ総上限を確認する。
                if (previous == null && countHomes(con, player, null) >= totalLimit) {
                    con.rollback();
                    return SaveResult.TOTAL_LIMIT;
                }
                // ワールド内の件数が増える新規作成・移動時だけ保存先の上限を確認する。
                if ((previous == null || !previous.world().equals(home.world()))
                        && countHomes(con, player, home.world()) >= worldLimit) {
                    con.rollback();
                    return SaveResult.WORLD_LIMIT;
                }
                // 上限確認と書き込みは同じ接続で行い、失敗時はロールバックする。
                String sql = previous == null
                        ? "INSERT INTO ecohome_homes(world,x,y,z,yaw,pitch,player_uuid,home_name) VALUES(?,?,?,?,?,?,?,?)"
                        : "UPDATE ecohome_homes SET world=?,x=?,y=?,z=?,yaw=?,pitch=? WHERE player_uuid=? AND home_name=?";
                try (PreparedStatement statement = con.prepareStatement(sql)) {
                    statement.setString(1, home.world());
                    statement.setDouble(2, home.x());
                    statement.setDouble(3, home.y());
                    statement.setDouble(4, home.z());
                    statement.setFloat(5, home.yaw());
                    statement.setFloat(6, home.pitch());
                    statement.setString(7, player.toString());
                    statement.setString(8, name);
                    statement.executeUpdate();
                }
                con.commit();
                return SaveResult.SAVED;
            } catch (SQLException ex) {
                con.rollback();
                throw ex;
            }
        }
    }
}

