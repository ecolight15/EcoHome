package jp.minecraftuser.ecohome.command;

import jp.minecraftuser.ecohome.EcoHome;
import org.bukkit.command.CommandSender;

/**
 * 指定プレイヤーのホーム設定を削除する管理コマンド。
 */
public final class DelPlHomeCommand extends AbstractHomeCommand {
    /**
     * コンソールやコマンドブロックからも使える他人向け削除コマンドを作成する。
     *
     * @param plugin コマンドを所有するプラグイン
     * @param name コマンド名
     */
    public DelPlHomeCommand(EcoHome plugin, String name) {
        super(plugin, name, true, true, true);
    }

    /**
     * 指定された対象のホーム削除を依頼する。
     *
     * @param sender コマンド実行者
     * @param args プレイヤー名とホーム名を含む引数
     * @return コマンドを処理したことを示すtrue
     */
    @Override
    public boolean worker(CommandSender sender, String[] args) {
        Target target = getTarget(sender, args);
        if (target != null) deleteHome(sender, target);
        return true;
    }
}

