package jp.minecraftuser.ecohome.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.*;

import java.util.UUID;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

/** 任意依存プラグインのUUID検索API呼び出しを検証する。 */
class EcoUuidLookupTest {
    /** プラグインが有効な場合だけAPIを呼び出すことを確認する。 */
    @Test
    void invokesOptionalLatestUuidApiOnlyWhenPluginIsEnabled() {
        UUID expected = UUID.randomUUID();
        Plugin plugin = mock(Plugin.class, withSettings().extraInterfaces(LatestUuidApi.class));
        LatestUuidApi api = (LatestUuidApi) plugin;
        when(plugin.isEnabled()).thenReturn(true);
        when(api.latestUUID("KnownName")).thenReturn(expected);

        assertEquals(expected, EcoUuidLookup.latestUUID(plugin, "KnownName"));
        verify(api).latestUUID("KnownName");
        when(plugin.isEnabled()).thenReturn(false);
        assertNull(EcoUuidLookup.latestUUID(plugin, "KnownName"));
    }

    /** 任意プラグインが存在しない場合は検索結果なしとなることを確認する。 */
    @Test
    void safelyReturnsNoMatchWhenOptionalPluginIsMissing() {
        assertNull(EcoUuidLookup.latestUUID(null, "UnknownName"));
    }
}
