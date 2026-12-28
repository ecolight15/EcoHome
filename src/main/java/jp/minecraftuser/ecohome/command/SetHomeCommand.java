package jp.minecraftuser.ecohome.command;

import jp.minecraftuser.ecohome.EcoHome;
import org.bukkit.command.CommandSender;

/**
 * 現在位置を自分のホームとして保存するコマンド。
 */
public final class SetHomeCommand extends AbstractHomeCommand {
    /**
     * プレイヤー専用の自分向け保存コマンドを作成する。
     *
     * @param plugin コマンドを所有するプラグイン
     * @param name コマンド名
     */
    public SetHomeCommand(EcoHome plugin, String name) { super(plugin, name, false, false, false); }

    /**
     * 対象を解決して現在位置の保存を依頼する。
     *
     * @param sender コマンド実行者
     * @param args ホーム名を含む引数
     * @return コマンドを処理したことを示すtrue
     */
    @Override
    public boolean worker(CommandSender sender, String[] args) {
        Target target = getTarget(sender, args);
        if (target != null) saveHome(sender, target);
        return true;
    }
}
