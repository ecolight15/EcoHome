package jp.minecraftuser.ecohome.util;

import java.util.UUID;

/** 反射呼び出しをテストするためのUUID検索API。 */
public interface LatestUuidApi {
    /** 名前に対応するUUIDを返す。 */
    UUID latestUUID(String name);
}
