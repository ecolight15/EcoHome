package jp.minecraftuser.ecohome.config;

import jp.minecraftuser.ecoframework.ConfigFrame;
import jp.minecraftuser.ecoframework.PluginFrame;

/**
 * EcoHomeの設定ファイルをEcoFrameworkに接続する。
 */
public final class EcoHomeConfig extends ConfigFrame {
    /**
     * 指定プラグインに対応する設定管理を作成する。
     *
     * @param plugin 設定ファイルを所有するプラグイン
     */
    public EcoHomeConfig(PluginFrame plugin) {
        super(plugin);
    }
}
