package jp.minecraftuser.ecohome.util;

import java.util.Collection;
import java.util.Locale;
import org.bukkit.permissions.PermissionAttachmentInfo;

/**
 * 権限ノードと設定値からホーム数の上限を解決する。
 */
public final class HomeLimits {
    /**
     * ユーティリティークラスのインスタンス化を防ぐ。
     */
    private HomeLimits() { }

    /**
     * 指定接頭辞の有効な数値権限の最大値を返し、該当がなければ設定値を使う。
     *
     * @param permissions プレイヤーの有効権限情報
     * @param prefix 検索対象の小文字の権限接頭辞
     * @param fallback 対応する権限がない場合の既定値
     * @return 解決した上限。既定値が負の場合は0
     */
    public static int limit(Collection<PermissionAttachmentInfo> permissions, String prefix, int fallback) {
        int highest = -1;
        for (PermissionAttachmentInfo info : permissions) {
            if (!info.getValue()) continue;
            String permission = info.getPermission().toLowerCase(Locale.ROOT);
            if (!permission.startsWith(prefix)) continue;
            String suffix = permission.substring(prefix.length());
            if (!suffix.matches("[0-9]{1,10}")) continue;
            try {
                highest = Math.max(highest, Integer.parseInt(suffix));
            } catch (NumberFormatException ignored) {
                // 10桁でもintの範囲を超える権限値は無視する。
            }
        }
        return highest < 0 ? Math.max(0, fallback) : highest;
    }

    /**
     * ワールド固有、共通ワールド、設定値の順で上限を選ぶ。
     *
     * @param permissions プレイヤーの有効権限情報
     * @param world 保存先ワールド名
     * @param fallback 対応する権限がない場合の既定値
     * @return 解決したワールド別上限
     */
    public static int worldLimit(Collection<PermissionAttachmentInfo> permissions, String world, int fallback) {
        int generic = limit(permissions, "ecohome.limit.world.", fallback);
        return limit(permissions, "ecohome.limit.world." + world.toLowerCase(Locale.ROOT) + ".", generic);
    }
}


