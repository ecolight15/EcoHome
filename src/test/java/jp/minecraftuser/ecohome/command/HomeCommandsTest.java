package jp.minecraftuser.ecohome.command;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Logger;
import jp.minecraftuser.ecohome.EcoHome;
import jp.minecraftuser.ecohome.config.EcoHomeConfig;
import jp.minecraftuser.ecohome.data.Home;
import jp.minecraftuser.ecohome.db.HomeStore;
import jp.minecraftuser.ecohome.db.HomeStore.HomeStatus;
import jp.minecraftuser.ecohome.db.HomeStore.SaveResult;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Server;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;

/** ホームコマンドの対象解決、権限、操作の振り分けを検証する。 */
class HomeCommandsTest {
    private EcoHome plugin;
    private HomeStore store;
    private Player player;
    private World world;
    private Server server;
    private PluginManager pluginManager;
    private EcoHomeConfig config;
    private UUID uuid;

    /** サーバー、プレイヤー、DBのモックを用意する。 */
    @BeforeEach
    @SuppressWarnings({"unchecked", "rawtypes"})
    void setUp() throws Exception {
        plugin = mock(EcoHome.class);
        store = mock(HomeStore.class);
        player = mock(Player.class);
        world = mock(World.class);
        server = mock(Server.class);
        pluginManager = mock(PluginManager.class);
        config = mock(EcoHomeConfig.class);
        uuid = UUID.randomUUID();
        when(plugin.getLogger()).thenReturn(Logger.getLogger("EcoHomeTest"));
        when(plugin.getDefaultConfig()).thenReturn(config);
        when(config.getInt(anyString())).thenReturn(2);
        when(plugin.getServer()).thenReturn(server);
        when(server.getPluginManager()).thenReturn(pluginManager);
        when(pluginManager.getPlugin("EcoMQTTServerLog")).thenReturn(null);
        when(server.getPlayerExact("Player")).thenReturn(player);
        when(server.getWorld("world")).thenReturn(world);
        when(player.getWorld()).thenReturn(world);
        when(world.getName()).thenReturn("world");
        when(player.getName()).thenReturn("Player");
        when(player.getUniqueId()).thenReturn(uuid);
        when(player.getPlayer()).thenReturn(player);
        when(player.isOnline()).thenReturn(true);
        when(player.hasPermission(anyString())).thenReturn(true);
        when(player.getEffectivePermissions()).thenReturn(Collections.emptySet());
        when(player.getLocation()).thenReturn(new Location(world, 1, 2, 3, 45, 10));
        when(player.teleport(any(Location.class))).thenReturn(true);
        when(store.save(eq(uuid), anyString(), any(Home.class), anyInt(), anyInt())).thenReturn(SaveResult.SAVED);
        when(store.delete(eq(uuid), anyString())).thenReturn(true);
        when(store.find(eq(uuid), anyString())).thenReturn(new Home("world", 1, 2, 3, 45, 10));
        when(store.getHomeStatus(any(UUID.class), anyString(), anyString()))
                .thenReturn(new HomeStatus(new Home("world", 1, 2, 3, 45, 10), 1, 1));
        // コマンドの動作を単独で検証できるよう、非同期要求をテスト内で即時実行する。
        doAnswer(call -> {
            EcoHome.DatabaseOperation operation = call.getArgument(1);
            Consumer callback = call.getArgument(2);
            callback.accept(operation.run(store));
            return null;
        }).when(plugin).submit(any(), any(), any());
    }

    /** 8種類のコマンドが正しいDB操作やテレポートを依頼することを確認する。 */
    @Test
    void individualCommandsDispatchTheirOperations() throws Exception {
        assertTrue(new SetHomeCommand(plugin, "sethome").execute(player, new String[0]));
        assertTrue(new SetPlHomeCommand(plugin, "setplhome").execute(player, new String[]{"Player", "Base"}));
        assertTrue(new DelHomeCommand(plugin, "delhome").execute(player, new String[]{"Base"}));
        assertTrue(new DelPlHomeCommand(plugin, "delplhome").execute(player, new String[]{"Player", "Base"}));
        verify(store).save(eq(uuid), eq(""), any(Home.class), eq(2), eq(2));
        verify(store).save(eq(uuid), eq("base"), any(Home.class), eq(2), eq(2));
        verify(store, times(2)).delete(uuid, "base");
        verify(plugin, times(2)).removeHomeName(uuid, "base");
        verify(plugin).addHomeName(uuid, "");
        verify(plugin).addHomeName(uuid, "base");

        assertTrue(new HomeCommand(plugin, "home").execute(player, new String[0]));
        assertTrue(new PlHomeCommand(plugin, "plhome").execute(player, new String[]{"Player", "Base"}));
        verify(player, times(2)).teleport(any(Location.class));
        assertTrue(new InfoHomeCommand(plugin, "infohome").execute(player, new String[0]));
        assertTrue(new InfoPlHomeCommand(plugin, "infoplhome").execute(player, new String[]{"Player", "Base"}));
        verify(store).find(uuid, "");
        verify(store, times(2)).find(uuid, "base");
        verify(store).getHomeStatus(uuid, "", "world");
    }

    /** 名前なしホームは名前を省略し、名前付きホームは従来どおり表示することを確認する。 */
    @Test
    void displaysOptionalHomeNameForSuccessfulOperations() {
        new SetHomeCommand(plugin, "sethome").execute(player, new String[0]);
        new SetPlHomeCommand(plugin, "setplhome").execute(player, new String[]{"Player", "Base"});
        new DelHomeCommand(plugin, "delhome").execute(player, new String[0]);
        new DelPlHomeCommand(plugin, "delplhome").execute(player, new String[]{"Player", "Base"});
        new HomeCommand(plugin, "home").execute(player, new String[0]);
        new PlHomeCommand(plugin, "plhome").execute(player, new String[]{"Player", "Base"});
        new InfoHomeCommand(plugin, "infohome").execute(player, new String[0]);
        new InfoPlHomeCommand(plugin, "infoplhome").execute(player, new String[]{"Player", "Base"});

        verify(player).sendMessage("§e[EcoHome] §rPlayer のホームを保存しました。");
        verify(player).sendMessage("§e[EcoHome] §rPlayer のホーム base を保存しました。");
        verify(player).sendMessage("§e[EcoHome] §rPlayer のホームを削除しました。");
        verify(player).sendMessage("§e[EcoHome] §rPlayer のホーム base を削除しました。");
        verify(player).sendMessage("§e[EcoHome] §rPlayer のホームにテレポートしました。");
        verify(player).sendMessage("§e[EcoHome] §rPlayer のホーム base にテレポートしました。");
        verify(player).sendMessage("§e[EcoHome] §r§6━━ ホーム情報 ━━");
        verify(player).sendMessage("§e[EcoHome] §r§7保存先ワールド: §fworld");
        verify(player).sendMessage("§e[EcoHome] §r§7座標: §fX 1.00  Y 2.00  Z 3.00");
        verify(player).sendMessage("§e[EcoHome] §r§7向き: §fYaw 45.0  Pitch 10.0");
        verify(player).sendMessage("§e[EcoHome] §r§6ホーム設定可能数");
        verify(player).sendMessage("§e[EcoHome] §r§7全ワールド: §f1 / 2 §7(残り 1 件)");
        verify(player).sendMessage("§e[EcoHome] §r§7world: §f1 / 2 §7(残り 1 件)");
        verify(player).sendMessage("§e[EcoHome] §rPlayer のホーム base: World=world X=1.0 Y=2.0 Z=3.0 Yaw=45.0 Pitch=10.0");
    }

    /** 名前の有無にかかわらず、実際の権限上限と現在ワールドの件数で残数を計算する。 */
    @Test
    void infoHomeShowsRemainingQuotaForAllWorldsAndCurrentWorld() throws Exception {
        when(config.getInt("limits.total")).thenReturn(8);
        when(config.getInt("limits.per-world")).thenReturn(4);
        when(store.getHomeStatus(uuid, "", "world"))
                .thenReturn(new HomeStatus(null, 5, 2));

        new InfoHomeCommand(plugin, "infohome").execute(player, new String[0]);

        verify(store).getHomeStatus(uuid, "", "world");
        verify(player).sendMessage("§e[EcoHome] §r§7プレイヤー: §fPlayer");
        verify(player).sendMessage("§e[EcoHome] §r§7保存先: §c未登録");
        verify(player).sendMessage("§e[EcoHome] §r§7全ワールド: §f5 / 8 §7(残り 3 件)");
        verify(player).sendMessage("§e[EcoHome] §r§7world: §f2 / 4 §7(残り 2 件)");
        verify(player, never()).sendMessage(contains("ホーム名:"));
    }

    /** 未登録のホームについても名前の有無に応じたメッセージを表示することを確認する。 */
    @Test
    void displaysOptionalHomeNameWhenHomeIsMissing() throws Exception {
        when(store.find(eq(uuid), anyString())).thenReturn(null);
        new HomeCommand(plugin, "home").execute(player, new String[0]);
        new InfoPlHomeCommand(plugin, "infoplhome").execute(player, new String[]{"Player", "Base"});

        verify(player).sendMessage("§e[EcoHome] §rPlayer のホームは存在しません。");
        verify(player).sendMessage("§e[EcoHome] §rPlayer のホーム base は存在しません。");
    }

    /** 削除対象が存在しない場合は不在メッセージを表示し、キャッシュを変えない。 */
    @Test
    void reportsMissingHomeWhenDeleteFindsNoRow() throws Exception {
        when(store.delete(eq(uuid), anyString())).thenReturn(false);

        new DelHomeCommand(plugin, "delhome").execute(player, new String[0]);
        new DelPlHomeCommand(plugin, "delplhome").execute(player, new String[]{"Player", "Base"});

        verify(player).sendMessage("§e[EcoHome] §rPlayer のホームは存在しません。");
        verify(player).sendMessage("§e[EcoHome] §rPlayer のホーム base は存在しません。");
        verify(plugin, never()).removeHomeName(any(UUID.class), anyString());
    }

    /** 自分と他人のホームの両方で、成功時に移動元と実際の移動先に演出が出ることを確認する。 */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void playsTeleportEffectsAtOriginAndActualArrival(boolean other) {
        World originWorld = mock(World.class);
        World arrivalWorld = mock(World.class);
        Location origin = new Location(originWorld, 10, 64, 20);
        Location arrival = new Location(arrivalWorld, 30, 70, 40);
        when(player.getLocation()).thenReturn(origin, arrival);

        if (other) {
            new PlHomeCommand(plugin, "plhome").execute(player, new String[]{"Player"});
        } else {
            new HomeCommand(plugin, "home").execute(player, new String[0]);
        }

        InOrder order = inOrder(player, originWorld, arrivalWorld);
        order.verify(player).teleport(new Location(world, 1, 2, 3, 45, 10));
        order.verify(originWorld).spawnParticle(Particle.PORTAL, new Location(originWorld, 10, 65, 20),
                20, 0.3, 0.7, 0.3, 0.05);
        order.verify(originWorld).playSound(origin, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.0f);
        order.verify(arrivalWorld).playSound(arrival, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.0f);
        verify(world, never()).playSound(any(Location.class), any(Sound.class), anyFloat(), anyFloat());
    }

    /** テレポートがキャンセルされた場合は演出を再生しないことを確認する。 */
    @Test
    void doesNotPlayEffectsWhenTeleportIsCancelled() {
        World originWorld = mock(World.class);
        when(player.getLocation()).thenReturn(new Location(originWorld, 10, 64, 20));
        when(player.teleport(any(Location.class))).thenReturn(false);

        new HomeCommand(plugin, "home").execute(player, new String[0]);

        verifyNoInteractions(originWorld);
        verify(world, never()).playSound(any(Location.class), any(Sound.class), anyFloat(), anyFloat());
        verify(player).sendMessage("§e[EcoHome] §rテレポートがキャンセルされました。");
    }

    /** 他人向けコマンドの補完が可視のオンラインプレイヤーだけを返すことを確認する。 */
    @Test
    void playerArgumentCompletesOnlyVisibleOnlinePlayers() {
        doReturn(List.of(player)).when(server).getOnlinePlayers();
        when(player.canSee(player)).thenReturn(true);
        SetPlHomeCommand command = new SetPlHomeCommand(plugin, "setplhome");
        assertEquals(List.of("Player"), command.getTabComplete(player, null, "setplhome", new String[]{"pl"}));
        when(player.canSee(player)).thenReturn(false);
        assertTrue(command.getTabComplete(player, null, "setplhome", new String[]{"pl"}).isEmpty());
    }

    /** 全ホーム操作コマンドが対象者の登録済みホーム名を補完することを確認する。 */
    @Test
    void homeCommandsCompleteAllMatchingConfiguredNames() {
        doReturn(new OfflinePlayer[0]).when(server).getOfflinePlayers();
        when(plugin.getHomeNames(uuid)).thenReturn(List.of("", "Base", "Mine", "basecamp"));

        HomeCommand home = new HomeCommand(plugin, "home");
        assertEquals(List.of("Base", "Mine", "basecamp"),
                home.getTabComplete(player, null, "home", new String[]{""}));
        assertEquals(List.of("Mine"), home.getTabComplete(player, null, "home", new String[]{"m"}));
        DelHomeCommand delHome = new DelHomeCommand(plugin, "delhome");
        assertEquals(List.of("Mine"), delHome.getTabComplete(player, null, "delhome", new String[]{"m"}));
        InfoHomeCommand infoHome = new InfoHomeCommand(plugin, "infohome");
        assertEquals(List.of("Mine"), infoHome.getTabComplete(player, null, "infohome", new String[]{"m"}));

        PlHomeCommand plhome = new PlHomeCommand(plugin, "plhome");
        assertEquals(List.of("Base", "basecamp"),
                plhome.getTabComplete(player, null, "plhome", new String[]{"Player", "b"}));
        assertTrue(plhome.getTabComplete(player, null, "plhome", new String[]{"Unknown", ""}).isEmpty());
        InfoPlHomeCommand infoPlHome = new InfoPlHomeCommand(plugin, "infoplhome");
        assertEquals(List.of("Mine"),
                infoPlHome.getTabComplete(player, null, "infoplhome", new String[]{"Player", "m"}));
        DelPlHomeCommand delPlHome = new DelPlHomeCommand(plugin, "delplhome");
        assertEquals(List.of("Mine"),
                delPlHome.getTabComplete(player, null, "delplhome", new String[]{"Player", "m"}));
    }

    /** コンソールで他人のホームを表示でき、自分のホームは指定できないことを確認する。 */
    @Test
    void consoleCanInspectSpecifiedPlayerAndIsDirectedAwayFromOwnHome() {
        ConsoleCommandSender console = mock(ConsoleCommandSender.class);
        when(console.hasPermission(anyString())).thenReturn(true);
        new InfoPlHomeCommand(plugin, "infoplhome").execute(console, new String[]{"Player"});
        verify(console).sendMessage(contains("World=world X=1.0"));
        new InfoHomeCommand(plugin, "infohome").execute(console, new String[0]);
        verify(console).sendMessage(contains("/infoplhome"));
    }

    /** 権限がない場合はDB操作を行わないことを確認する。 */
    @Test
    void missingPermissionPreventsDatabaseOperation() {
        when(player.hasPermission("ecohome.sethome")).thenReturn(false);
        new SetHomeCommand(plugin, "sethome").execute(player, new String[0]);
        verifyNoInteractions(store);
    }

    /** EcoMQTTがない場合にBukkitの参加履歴から対象プレイヤーを解決できることを確認する。 */
    @Test
    void fallsBackToBukkitOfflinePlayerHistoryWithoutEcoMqtt() throws Exception {
        UUID offlineId = UUID.randomUUID();
        OfflinePlayer offlinePlayer = mock(OfflinePlayer.class);
        doReturn(new OfflinePlayer[]{offlinePlayer}).when(server).getOfflinePlayers();
        when(offlinePlayer.getName()).thenReturn("CachedPlayer");
        when(offlinePlayer.getUniqueId()).thenReturn(offlineId);
        when(store.find(eq(offlineId), anyString())).thenReturn(new Home("world", 1, 2, 3, 45, 10));
        when(store.save(eq(offlineId), eq("newhome"), any(Home.class), anyInt(), anyInt())).thenReturn(SaveResult.SAVED);
        new InfoPlHomeCommand(plugin, "infoplhome").execute(player, new String[]{"CachedPlayer"});
        new PlHomeCommand(plugin, "plhome").execute(player, new String[]{"CachedPlayer"});
        new SetPlHomeCommand(plugin, "setplhome").execute(player, new String[]{"CachedPlayer", "NewHome"});

        verify(pluginManager, times(3)).getPlugin("EcoMQTTServerLog");
        verify(store, times(2)).find(offlineId, "");
        verify(player).teleport(any(Location.class));
        verify(store).save(eq(offlineId), eq("newhome"), eq(new Home("world", 1, 2, 3, 45, 10)), eq(2), eq(2));

        ConsoleCommandSender console = mock(ConsoleCommandSender.class);
        new SetPlHomeCommand(plugin, "setplhome").execute(console, new String[]{"CachedPlayer", "AnotherHome"});
        verify(console).sendMessage(contains("コンソール"));
        verify(store, times(1)).save(any(), anyString(), any(), anyInt(), anyInt());
    }
}


