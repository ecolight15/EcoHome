package jp.minecraftuser.ecohome.command;

import jp.minecraftuser.ecohome.EcoHome;
import org.bukkit.command.CommandSender;

/**
 * 自分のホーム設定を削除するコマンド。
 */
public final class DelHomeCommand extends AbstractHomeCommand {
    /**
     * プレイヤー専用の自分向け削除コマンドを作成する。
     *
     * @param plugin コマンドを所有するプラグイン
     * @param name コマンド名
     */
    public DelHomeCommand(EcoHome plugin, String name) {
        super(plugin, name, false, false, false);
    }

    /**
     * 対象を解決してホーム削除を依頼する。
     *
     * @param sender コマンド実行者
     * @param args ホーム名を含む引数
     * @return コマンドを処理したことを示すtrue
     */
    @Override
    public boolean worker(CommandSender sender, String[] args) {
        Target target = getTarget(sender, args);
        if (target != null) deleteHome(sender, target);
        return true;
    }
}

