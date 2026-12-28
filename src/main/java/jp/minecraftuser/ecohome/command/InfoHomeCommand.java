package jp.minecraftuser.ecohome.command;

import jp.minecraftuser.ecohome.EcoHome;
import org.bukkit.command.CommandSender;

/**
 * 自分のホーム情報を表示するコマンド。
 */
public final class InfoHomeCommand extends AbstractHomeCommand {
    /**
     * 自分向け情報表示コマンドを作成する。
     *
     * @param plugin コマンドを所有するプラグイン
     * @param name コマンド名
     */
    public InfoHomeCommand(EcoHome plugin, String name) { super(plugin, name, false, true, false); }

    /**
     * 対象を解決してホーム情報の表示を依頼する。
     *
     * @param sender コマンド実行者
     * @param args ホーム名を含む引数
     * @return コマンドを処理したことを示すtrue
     */
    @Override
    public boolean worker(CommandSender sender, String[] args) {
        Target target = getTarget(sender, args);
        if (target != null) showHome(sender, target);
        return true;
    }
}
