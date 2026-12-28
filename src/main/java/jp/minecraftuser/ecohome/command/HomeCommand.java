package jp.minecraftuser.ecohome.command;

import jp.minecraftuser.ecohome.EcoHome;
import org.bukkit.command.CommandSender;

/**
 * 自分のホームにテレポートするコマンド。
 */
public final class HomeCommand extends AbstractHomeCommand {
    /**
     * プレイヤー専用の自分向けコマンドを作成する。
     *
     * @param plugin コマンドを所有するプラグイン
     * @param name コマンド名
     */
    public HomeCommand(EcoHome plugin, String name) { super(plugin, name, false, false, false); }

    /**
     * 対象を解決してテレポート処理を依頼する。
     *
     * @param sender コマンド実行者
     * @param args ホーム名を含む引数
     * @return コマンドを処理したことを示すtrue
     */
    @Override
    public boolean worker(CommandSender sender, String[] args) {
        Target target = getTarget(sender, args);
        if (target != null) teleportHome(sender, target);
        return true;
    }
}
