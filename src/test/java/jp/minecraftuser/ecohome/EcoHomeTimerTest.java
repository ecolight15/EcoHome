package jp.minecraftuser.ecohome;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;
import jp.minecraftuser.ecoframework.ConfigFrame;
import jp.minecraftuser.ecoframework.PluginFrame;
import jp.minecraftuser.ecoframework.TimerFrame;
import jp.minecraftuser.ecohome.db.HomeDatabaseProcess;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/** DBワーカーのタイマー登録と起動失敗時の後始末を検証する。 */
class EcoHomeTimerTest {
    /** ワーカーが登録された後、0 tick開始・20 tick周期で起動されることを確認する。 */
    @Test
    void registersAndSchedulesWorkerAtTwentyTickIntervals() throws Exception {
        checkTimerInitialization(false);
    }

    /** スケジューリング失敗時に未起動タイマーの登録が取り消されることを確認する。 */
    @Test
    void removesUnscheduledTimerOnSchedulingFailure() throws Exception {
        checkTimerInitialization(true);
    }

    /** モックスケジューラーで成功または失敗を再現し、ワーカーの停止まで検証する。 */
    private void checkTimerInitialization(boolean failScheduling) throws Exception {
        EcoHome plugin = mock(EcoHome.class, CALLS_REAL_METHODS);
        doReturn(Logger.getLogger("EcoHomeTimerTest")).when(plugin).getLogger();
        doReturn(mock(Server.class)).when(plugin).getServer();
        ConfigFrame config = mock(ConfigFrame.class);
        doReturn(config).when(plugin).getDefaultConfig();
        doNothing().when(plugin).submit(isNull(), any(), any());

        // PluginFrameの初期化を行わず、タイマー登録先だけをテスト用に差し替える。
        HashMap<String, TimerFrame> timers = new HashMap<>();
        Field timerMap = PluginFrame.class.getDeclaredField("timerMap");
        timerMap.setAccessible(true);
        timerMap.set(plugin, timers);

        BukkitScheduler scheduler = mock(BukkitScheduler.class);
        AtomicReference<Runnable> child = new AtomicReference<>();
        when(scheduler.runTaskAsynchronously(eq(plugin), any(Runnable.class))).thenAnswer(invocation -> {
            child.set(invocation.getArgument(1));
            return mock(BukkitTask.class);
        });
        when(scheduler.runTaskTimer(eq(plugin), any(Runnable.class), eq(0L), eq(20L))).thenAnswer(invocation -> {
            assertSame(invocation.getArgument(1), timers.get("EcoHome-database"));
            if (failScheduling) throw new IllegalStateException("test scheduling failure");
            return mock(BukkitTask.class);
        });

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            if (failScheduling) {
                assertThrows(IllegalStateException.class, plugin::initializeTimer);
                assertTrue(timers.isEmpty());
            } else {
                plugin.initializeTimer();
                assertInstanceOf(HomeDatabaseProcess.class, timers.get("EcoHome-database"));
            }
            verify(scheduler).runTaskTimer(eq(plugin), any(Runnable.class), eq(0L), eq(20L));

            Field processField = EcoHome.class.getDeclaredField("databaseProcess");
            processField.setAccessible(true);
            HomeDatabaseProcess process = (HomeDatabaseProcess) processField.get(plugin);
            process.childStop();
            Thread thread = new Thread(child.get(), "test-db-worker");
            thread.start();
            process.shutdown();
            thread.join(5000);
            assertFalse(thread.isAlive());
            if (!failScheduling) {
                process.cancel(); // 通常はPluginFrame.disable()が登録済みタイマーを停止する。
                verify(scheduler, atLeastOnce()).cancelTask(anyInt());
            }
        }
    }
}
