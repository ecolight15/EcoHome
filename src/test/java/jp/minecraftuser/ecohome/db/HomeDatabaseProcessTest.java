package jp.minecraftuser.ecohome.db;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;
import jp.minecraftuser.ecoframework.ConfigFrame;
import jp.minecraftuser.ecohome.EcoHome;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/** 非同期DBワーカーの処理順序、結果通知、停止処理を検証する。 */
class HomeDatabaseProcessTest {
    /** 途中で失敗しても順番に処理を続け、結果を親側で通知することを確認する。 */
    @Test
    void processesInOrderAndDeliversOnTheParentThreadAfterFailures() throws Exception {
        EcoHome plugin = plugin();
        CommandSender sender = mock(CommandSender.class);
        AtomicReference<Runnable> worker = new AtomicReference<>();
        try (MockedStatic<Bukkit> bukkit = scheduler(plugin, worker)) {
            HomeDatabaseProcess process = new HomeDatabaseProcess(plugin);
            List<Integer> operations = new ArrayList<>();
            List<Integer> callbacks = new ArrayList<>();
            CountDownLatch processed = new CountDownLatch(3);
            process.submit(sender, db -> { operations.add(1); processed.countDown(); return 1; }, callbacks::add);
            process.submit(sender, db -> { operations.add(2); processed.countDown(); throw new SQLException("test"); },
                    result -> fail("Failed requests must not invoke the success callback"));
            process.submit(sender, db -> { operations.add(3); processed.countDown(); return 3; }, callbacks::add);

            Thread thread = new Thread(worker.get(), "test-db-worker");
            thread.start();
            assertTrue(processed.await(5, TimeUnit.SECONDS));
            process.shutdown();
            thread.join(5000);
            assertFalse(thread.isAlive());
            assertEquals(List.of(1, 2, 3), operations);
            assertTrue(callbacks.isEmpty());
            process.run();
            assertEquals(List.of(1, 3), callbacks);
            verify(sender).sendMessage("§c[EcoHome] DB操作に失敗しました。");
        }
    }

    /** 停止要求前に受け付けたキューが終了前に処理されることを確認する。 */
    @Test
    void shutdownFinishesQueuedRequestsBeforeReturning() throws Exception {
        EcoHome plugin = plugin();
        AtomicReference<Runnable> worker = new AtomicReference<>();
        try (MockedStatic<Bukkit> bukkit = scheduler(plugin, worker)) {
            HomeDatabaseProcess process = new HomeDatabaseProcess(plugin);
            List<Integer> operations = new ArrayList<>();
            process.submit(mock(CommandSender.class), db -> { operations.add(1); return null; }, result -> {});
            process.submit(mock(CommandSender.class), db -> { operations.add(2); return null; }, result -> {});
            // ワーカー開始前に停止を要求し、終了処理が残キューを処理することを確認する。
            Thread thread = new Thread(worker.get(), "test-db-worker");
            process.childStop();
            thread.start();
            process.shutdown();
            thread.join(5000);
            assertFalse(thread.isAlive());
            assertEquals(List.of(1, 2), operations);
        }
    }

    /** プラグイン無効化後は結果のコールバックを実行しないことを確認する。 */
    @Test
    void suppressesDisabledCallbacks() throws Exception {
        EcoHome plugin = plugin();
        AtomicReference<Runnable> worker = new AtomicReference<>();
        try (MockedStatic<Bukkit> bukkit = scheduler(plugin, worker)) {
            HomeDatabaseProcess process = new HomeDatabaseProcess(plugin);
            List<Integer> callbacks = new ArrayList<>();
            process.submit(mock(CommandSender.class), db -> 1, callbacks::add);
            Thread thread = new Thread(worker.get(), "test-db-worker");
            process.childStop();
            thread.start();
            process.shutdown();
            thread.join(5000);
            when(plugin.isEnabled()).thenReturn(false);
            process.run();
            assertTrue(callbacks.isEmpty());
        }
    }

    /** ワーカー構築に必要な設定やサーバーを持つプラグインのモックを作る。 */
    private EcoHome plugin() {
        EcoHome plugin = mock(EcoHome.class);
        when(plugin.getLogger()).thenReturn(Logger.getLogger("HomeDatabaseProcessTest"));
        when(plugin.getServer()).thenReturn(mock(Server.class));
        ConfigFrame config = mock(ConfigFrame.class);
        when(config.getLong(anyString())).thenReturn(null);
        when(plugin.getDefaultConfig()).thenReturn(config);
        when(plugin.getDescription()).thenReturn(new PluginDescriptionFile("EcoHome", "1.0.0", "example.Main"));
        when(plugin.isEnabled()).thenReturn(true);
        return plugin;
    }

    /** 非同期ワーカーを捕捉し、テスト側で起動できるスケジューラーを用意する。 */
    private MockedStatic<Bukkit> scheduler(EcoHome plugin, AtomicReference<Runnable> worker) {
        BukkitScheduler scheduler = mock(BukkitScheduler.class);
        when(scheduler.runTaskAsynchronously(eq(plugin), any(Runnable.class))).thenAnswer(invocation -> {
            worker.set(invocation.getArgument(1));
            return mock(BukkitTask.class);
        });
        when(scheduler.runTaskTimer(eq(plugin), any(Runnable.class), anyLong(), anyLong()))
                .thenReturn(mock(BukkitTask.class));
        MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
        return bukkit;
    }
}


