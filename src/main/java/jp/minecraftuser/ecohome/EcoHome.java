package jp.minecraftuser.ecohome;

import java.io.File;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;
import jp.minecraftuser.ecoframework.PluginFrame;
import jp.minecraftuser.ecohome.command.DelHomeCommand;
import jp.minecraftuser.ecohome.command.DelPlHomeCommand;
import jp.minecraftuser.ecohome.command.HomeCommand;
import jp.minecraftuser.ecohome.command.InfoHomeCommand;
import jp.minecraftuser.ecohome.command.InfoPlHomeCommand;
import jp.minecraftuser.ecohome.command.PlHomeCommand;
import jp.minecraftuser.ecohome.command.SetHomeCommand;
import jp.minecraftuser.ecohome.command.SetPlHomeCommand;
import jp.minecraftuser.ecohome.config.EcoHomeConfig;
import jp.minecraftuser.ecohome.db.HomeStore;
import jp.minecraftuser.ecohome.db.HomeDatabaseProcess;
import org.bukkit.command.CommandSender;

/**
 * EcoFramework上でホームのDB、コマンド、非同期処理を管理するプラグイン。
 */
public final class EcoHome extends PluginFrame {
    /** ホームDBの非同期処理を管理するワーカー。 */
    private HomeDatabaseProcess databaseProcess;
    /** EcoFrameworkの初期化を開始したかどうか。 */
    private boolean initialized;
    /** タブ補完に使用するプレイヤーごとの設定済みホーム名。 */
    private volatile Map<UUID, List<String>> homeNames = Map.of();

    /**
     * プラグインインスタンスを作成する。
     */
    public EcoHome() {
    }

    /**
     * 設定を用意して各機能を初期化し、失敗時はプラグインを無効化する。
     */
    @Override
    public void onEnable() {
        saveDefaultConfig();
        initialized = true;
        try {
            initialize();
        } catch (Exception ex) {
            getLogger().log(Level.SEVERE, "DBを初期化できません。EcoHomeを停止します。", ex);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    /**
     * DB接続先とホーム上限の設定項目を登録する。
     */
    @Override
    protected void initializeConfig() {
        EcoHomeConfig config = new EcoHomeConfig(this);
        config.registerString("database.type");
        config.registerString("database.file");
        config.registerString("database.name");
        config.registerString("database.server");
        config.registerString("database.user");
        config.registerString("database.pass");
        config.registerInt("limits.total");
        config.registerInt("limits.per-world");
        registerPluginConfig(config);
    }

    /**
     * 設定されたSQLiteまたはMySQLのホームDBを初期化する。
     *
     * @throws IllegalStateException DBの設定または初期化に失敗した場合
     */
    @Override
    protected void initializeDB() {
        EcoHomeConfig config = (EcoHomeConfig) getDefaultConfig();
        Thread thread = Thread.currentThread();
        ClassLoader previousLoader = thread.getContextClassLoader();
        try {
            // HikariCPがドライバーを検索できるよう、一時的にプラグインのクラスローダーを使う。
            thread.setContextClassLoader(getClass().getClassLoader());
            String type = config.getString("database.type");
            if ("sqlite".equalsIgnoreCase(type)) {
                String filename = config.getString("database.file");
                if (filename == null || filename.trim().isEmpty()) throw new IllegalArgumentException("database.file is empty");
                // 相対パスはデータフォルダー基準とし、保存先ディレクトリーを作成する。
                Path base = getDataFolder().toPath().toAbsolutePath().normalize();
                Path path = new File(filename).toPath();
                path = (path.isAbsolute() ? path : base.resolve(path)).toAbsolutePath().normalize();
                File parent = path.getParent().toFile();
                if (!parent.isDirectory() && !parent.mkdirs()) throw new IllegalArgumentException("Cannot create database directory");
                // JdbcSqliteはデータフォルダーを前置するため、そこからの相対パスに変換する。
                registerPluginDB(new HomeStore(this, base.relativize(path).toString(), "home"));
            } else if ("mysql".equalsIgnoreCase(type)) {
                registerPluginDB(new HomeStore(this, config.getString("database.server"), config.getString("database.user"),
                        config.getString("database.pass"), config.getString("database.name"), "home"));
            } else {
                throw new IllegalArgumentException("Unsupported database.type: " + type);
            }
        } catch (Exception ex) {
            throw new IllegalStateException("DBを初期化できません", ex);
        } finally {
            thread.setContextClassLoader(previousLoader);
        }
    }

    /**
     * 各ホームコマンドをEcoFrameworkに登録する。
     */
    @Override
    protected void initializeCommand() {
        registerPluginCommand(new SetHomeCommand(this, "sethome"));
        registerPluginCommand(new HomeCommand(this, "home"));
        registerPluginCommand(new DelHomeCommand(this, "delhome"));
        registerPluginCommand(new InfoHomeCommand(this, "infohome"));
        registerPluginCommand(new SetPlHomeCommand(this, "setplhome"));
        registerPluginCommand(new PlHomeCommand(this, "plhome"));
        registerPluginCommand(new DelPlHomeCommand(this, "delplhome"));
        registerPluginCommand(new InfoPlHomeCommand(this, "infoplhome"));
    }

    /**
     * DBワーカーを登録し、メインスレッドの結果受信を20 tick間隔で起動する。
     */
    @Override
    protected void initializeTimer() {
        databaseProcess = new HomeDatabaseProcess(this);
        registerPluginTimer(databaseProcess);
        try {
            databaseProcess.runTaskTimer(this, 0L, 20L);
        } catch (RuntimeException ex) {
            // 未起動のBukkitRunnableはdisable時にキャンセルできないため登録を戻す。
            timerMap.remove(databaseProcess.getName());
            throw ex;
        }
        submit(null, HomeStore::getAllHomeNames, names -> homeNames = names);
    }

    /**
     * ワーカースレッドで実行する、戻り値付きDB操作。
     *
     * @param <T> 操作結果の型
     */
    @FunctionalInterface
    public interface DatabaseOperation<T> {
        /**
         * 指定されたストアでDB操作を実行する。
         *
         * @param store 操作対象のホームDB
         * @return DB操作の結果
         * @throws SQLException DB操作に失敗した場合
         */
        T run(HomeStore store) throws SQLException;
    }

    /**
     * DB操作をキューに入れ、成功結果をメインスレッドのコールバックに渡す。
     * 失敗時はコールバックを呼ばず、実行者にエラーを通知する。
     *
     * @param <T> 操作結果の型
     * @param sender エラーの通知先
     * @param operation ワーカースレッドで実行するDB操作
     * @param callback 成功時に結果を受け取る処理
     */
    public <T> void submit(CommandSender sender, DatabaseOperation<T> operation, Consumer<T> callback) {
        databaseProcess.submit(sender, operation, callback);
    }

    /**
     * 指定プレイヤーの設定済みホーム名を返す。
     *
     * @param player ホーム所有者のUUID
     * @return 補完に使う変更不可のホーム名一覧
     */
    public List<String> getHomeNames(UUID player) {
        return homeNames.getOrDefault(player, List.of());
    }

    /**
     * 新しいホーム名をタブ補完キャッシュに追加する。
     *
     * @param player ホーム所有者のUUID
     * @param name 保存に成功したホーム名
     */
    public synchronized void addHomeName(UUID player, String name) {
        Map<UUID, List<String>> updated = new HashMap<>(homeNames);
        List<String> names = new ArrayList<>(updated.getOrDefault(player, List.of()));
        if (names.contains(name)) return;
        names.add(name);
        names.sort(String.CASE_INSENSITIVE_ORDER);
        updated.put(player, List.copyOf(names));
        homeNames = Map.copyOf(updated);
    }

    /**
     * 削除したホーム名をタブ補完キャッシュから取り除く。
     *
     * @param player ホーム所有者のUUID
     * @param name 削除したホーム名
     */
    public synchronized void removeHomeName(UUID player, String name) {
        List<String> current = homeNames.get(player);
        if (current == null || !current.contains(name)) return;
        Map<UUID, List<String>> updated = new HashMap<>(homeNames);
        List<String> names = new ArrayList<>(current);
        names.remove(name);
        if (names.isEmpty()) updated.remove(player);
        else updated.put(player, List.copyOf(names));
        homeNames = Map.copyOf(updated);
    }

    /**
     * ワーカーの終了を待ってからEcoFrameworkのリソースを解放する。
     */
    @Override
    public void onDisable() {
        if (databaseProcess != null) databaseProcess.shutdown();
        if (initialized) disable();
    }
}
