package jp.minecraftuser.ecohome.command;

import jp.minecraftuser.ecohome.EcoHome;
import org.bukkit.command.CommandSender;

/**
 * 指定プレイヤーのホーム情報を表示するコマンド。
 */
public final class InfoPlHomeCommand extends AbstractHomeCommand {
    /**
     * コンソールやコマンドブロックからも使える情報表示コマンドを作成する。
     *
     * @param plugin コマンドを所有するプラグイン
     * @param name コマンド名
     */
    public InfoPlHomeCommand(EcoHome plugin, String name) { super(plugin, name, true, true, true); }

    /**
     * 指定された対象のホーム情報表示を依頼する。
     *
     * @param sender コマンド実行者
     * @param args プレイヤー名とホーム名を含む引数
     * @return コマンドを処理したことを示すtrue
     */
    @Override
    public boolean worker(CommandSender sender, String[] args) {
        Target target = getTarget(sender, args);
        if (target != null) showHome(sender, target);
        return true;
    }
}
