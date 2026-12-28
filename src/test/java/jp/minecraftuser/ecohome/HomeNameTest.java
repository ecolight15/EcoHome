package jp.minecraftuser.ecohome;

import static org.junit.jupiter.api.Assertions.*;
import jp.minecraftuser.ecohome.command.AbstractHomeCommand;
import org.junit.jupiter.api.Test;

/** ホーム名として受け付ける文字と長さを検証する。 */
class HomeNameTest {
    /** 国際文字と空名を許可し、長すぎる名前や不正な文字を拒否することを確認する。 */
    @Test
    void acceptsInternationalNamesAndRejectsUnsafeInput() {
        assertTrue(AbstractHomeCommand.validHomeName(""));
        assertTrue(AbstractHomeCommand.validHomeName("自宅.拠点-1"));
        assertTrue(AbstractHomeCommand.validHomeName("a".repeat(32)));
        assertFalse(AbstractHomeCommand.validHomeName("a".repeat(33)));
        assertFalse(AbstractHomeCommand.validHomeName("自宅　拠点"));
        assertFalse(AbstractHomeCommand.validHomeName("a\nb"));
        assertFalse(AbstractHomeCommand.validHomeName("§cHome"));
    }
}
