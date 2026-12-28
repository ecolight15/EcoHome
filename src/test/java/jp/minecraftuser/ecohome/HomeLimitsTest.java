package jp.minecraftuser.ecohome;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import jp.minecraftuser.ecohome.util.HomeLimits;
import org.bukkit.permissions.Permissible;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.junit.jupiter.api.Test;

/** 権限と設定からホーム上限を解決する処理を検証する。 */
class HomeLimitsTest {
    /** 指定したノードと値を持つテスト用権限情報を作る。 */
    private static PermissionAttachmentInfo permission(String node, boolean value) {
        Permissible permissible = (Permissible) Proxy.newProxyInstance(Permissible.class.getClassLoader(),
                new Class<?>[]{Permissible.class}, (proxy, method, args) -> null);
        return new PermissionAttachmentInfo(permissible, node, null, value);
    }

    /** 有効な権限の最大値を選び、不正値と無効な権限を無視することを確認する。 */
    @Test
    void resolvesHighestGrantedLimitAndIgnoresInvalidPermissions() {
        List<PermissionAttachmentInfo> permissions = Arrays.asList(
                permission("ecohome.limit.total.0", true),
                permission("ecohome.limit.total.5", true),
                permission("ecohome.limit.total.8", false),
                permission("ecohome.limit.total.-1", true),
                permission("ecohome.limit.total.9999999999", true));
        assertEquals(5, HomeLimits.limit(permissions, "ecohome.limit.total.", 2));
        assertEquals(0, HomeLimits.limit(Collections.emptyList(), "ecohome.limit.total.", -1));
    }

    /** ワールド固有権限、共通権限、設定値の優先順位を確認する。 */
    @Test
    void worldSpecificOverridesGenericAndGenericOverridesDefault() {
        List<PermissionAttachmentInfo> permissions = Arrays.asList(
                permission("ecohome.limit.world.4", true),
                permission("ecohome.limit.world.world_nether.1", true),
                permission("ecohome.limit.world.world_nether.3", false));
        assertEquals(1, HomeLimits.worldLimit(permissions, "WORLD_NETHER", 2));
        assertEquals(4, HomeLimits.worldLimit(permissions, "world", 2));
        assertEquals(2, HomeLimits.worldLimit(Collections.emptyList(), "world", 2));
    }
}
