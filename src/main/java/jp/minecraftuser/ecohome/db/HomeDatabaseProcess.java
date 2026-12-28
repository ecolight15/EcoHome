package jp.minecraftuser.ecohome.db;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Level;
import jp.minecraftuser.ecoframework.async.AsyncFrame;
import jp.minecraftuser.ecoframework.async.AsyncProcessFrame;
import jp.minecraftuser.ecoframework.async.PayloadFrame;
import jp.minecraftuser.ecohome.EcoHome;
import org.bukkit.command.CommandSender;

/**
 * EcoFrameworkの非同期ワーカーでDB操作を順番に実行し、結果を親側へ返す。
 */
public final class HomeDatabaseProcess extends AsyncProcessFrame {
    /**
     * 子ワーカーの終了を親に通知する。
     * AsyncFrameのコンストラクターは、このクラスのフィールド初期化より先にclone()を呼ぶ。
     */
    private CountDownLatch stopped;

    /**
     * 親側のワーカーを作成し、EcoFrameworkに子側を起動させる。
     *
     * @param plugin ワーカーを所有するプラグイン
     */
    public HomeDatabaseProcess(EcoHome plugin) {
        super(plugin, "EcoHome-database");
    }

    /**
     * 子側ワーカーを作成し、終了通知を親と共有する。
     *
     * @param plugin ワーカーを所有するプラグイン
     * @param name ワーカー名
     * @param parent 親側ワーカー
     */
    private HomeDatabaseProcess(EcoHome plugin, String name, HomeDatabaseProcess parent) {
        super(plugin, name, parent);
        stopped = parent.stopped;
    }

    /**
     * 親の構築中に終了通知を用意して子側ワーカーを生成する。
     *
     * @return 新しい子側ワーカー
     */
    @Override
    protected AsyncFrame clone() {
        stopped = new CountDownLatch(1);
        return new HomeDatabaseProcess((EcoHome) plg, name, this);
    }

    /**
     * DB操作と結果通知を子側のキューに投入する。
     *
     * @param <T> 操作結果の型
     * @param sender エラーの通知先
     * @param operation ワーカースレッドで実行するDB操作
     * @param callback メインスレッドで成功結果を受け取る処理
     */
    public <T> void submit(CommandSender sender, EcoHome.DatabaseOperation<T> operation, Consumer<T> callback) {
        sendData(new Request<>((EcoHome) plg, sender, operation, callback));
    }

    /**
     * 子スレッドでDB操作を実行し、成否を親側のキューに送る。
     *
     * @param payload 実行するDB操作の要求
     */
    @Override
    protected void executeProcess(PayloadFrame payload) {
        Request<?> request = (Request<?>) payload;
        try {
            request.execute((HomeStore) plg.getDB("home"));
        } catch (Exception ex) {
            log.log(Level.SEVERE, "ホームのDB操作に失敗しました。", ex);
            request.failed = true;
        }
        receiveData(request);
    }

    /**
     * メインスレッドで成功時のコールバックまたは失敗通知を実行する。
     *
     * @param payload 処理済みのDB操作の要求
     */
    @Override
    protected void executeReceive(PayloadFrame payload) {
        Request<?> request = (Request<?>) payload;
        if (!plg.isEnabled()) return;
        try {
            if (request.failed) {
                if (request.sender != null) request.sender.sendMessage("§c[EcoHome] DB操作に失敗しました。");
            } else {
                request.deliver();
            }
        } catch (RuntimeException ex) {
            log.log(Level.SEVERE, "DB処理の結果を通知できませんでした。", ex);
        }
    }

    /**
     * 停止前に受け付けた残りのDB操作を処理する。
     */
    @Override
    protected void finalizeProcess() {
        // childStop()で通常ループが終わった後、DBを閉じる前に残キューを処理する。
        PayloadFrame payload;
        while ((payload = queue.poll()) != null) executeProcess(payload);
    }

    /**
     * 子側の処理ループ終了を親に通知する。
     */
    @Override
    protected void childRun() {
        try {
            super.childRun();
        } finally {
            stopped.countDown();
        }
    }

    /**
     * 子側に停止を要求し、最大30秒間処理の完了を待つ。
     * タイムアウトまたは割り込み時は警告を記録し、待機を終了する。
     */
    public void shutdown() {
        childStop();
        try {
            if (!stopped.await(30, TimeUnit.SECONDS)) {
                log.warning("DB処理が時間内に終了しませんでした。DBを閉じます。");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warning("DB処理の終了待機が中断されました。");
        }
    }

    /**
     * DB操作、結果、通知先を親子ワーカー間で受け渡す要求。
     *
     * @param <T> 操作結果の型
     */
    private static final class Request<T> extends PayloadFrame {
        /** DB操作に失敗した場合の通知先。 */
        private final transient CommandSender sender;
        /** 子ワーカーで実行するDB操作。 */
        private final transient EcoHome.DatabaseOperation<T> operation;
        /** 成功時に親ワーカーから呼び出す処理。 */
        private final transient Consumer<T> callback;
        /** DB操作の成功結果。 */
        private transient T result;
        /** DB操作が失敗したかどうか。 */
        private boolean failed;

        /**
         * 要求元、DB操作、成功時の通知処理を保持する。
         *
         * @param plugin 要求を所有するプラグイン
         * @param sender エラーの通知先
         * @param operation 実行するDB操作
         * @param callback 成功時の結果通知処理
         */
        private Request(EcoHome plugin, CommandSender sender, EcoHome.DatabaseOperation<T> operation,
                        Consumer<T> callback) {
            super(plugin);
            this.sender = sender;
            this.operation = operation;
            this.callback = callback;
        }

        /**
         * 子スレッドでDB操作を実行して結果を保持する。
         *
         * @param store 操作対象のホームDB
         * @throws java.sql.SQLException DB操作に失敗した場合
         */
        private void execute(HomeStore store) throws java.sql.SQLException {
            result = operation.run(store);
        }

        /**
         * 保持した結果を成功時コールバックに渡す。
         */
        private void deliver() {
            callback.accept(result);
        }
    }
}


