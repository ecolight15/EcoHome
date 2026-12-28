package jp.minecraftuser.ecohome.util;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.UUID;
import org.bukkit.plugin.Plugin;

/**
 * EcoMQTTServerLogが存在しない環境でも使えるUUID検索窓口。
 */
public final class EcoUuidLookup {
    /**
     * ユーティリティークラスのインスタンス化を防ぐ。
     */
    private EcoUuidLookup() { }

    /**
     * 有効なプラグインのlatestUUIDを反射で呼び、取得できなければnullを返す。
     *
     * @param plugin EcoMQTTServerLogのプラグイン。存在しない場合はnull
     * @param name 検索するプレイヤー名
     * @return 対応するUUID。取得できなかった場合はnull
     */
    public static UUID latestUUID(Plugin plugin, String name) {
        if (plugin == null || !plugin.isEnabled()) return null;
        try {
            Method method = plugin.getClass().getMethod("latestUUID", String.class);
            Object result = method.invoke(plugin, name);
            return result instanceof UUID uuid ? uuid : null;
        } catch (NoSuchMethodException | IllegalAccessException | InvocationTargetException ex) {
            plugin.getLogger().warning("EcoMQTTServerLog.latestUUIDを呼び出せません: " + ex.getMessage());
            return null;
        }
    }
}

