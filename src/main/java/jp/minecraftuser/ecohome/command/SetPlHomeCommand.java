package jp.minecraftuser.ecohome.command;

import jp.minecraftuser.ecohome.EcoHome;
import org.bukkit.command.CommandSender;

/**
 * 現在位置を指定プレイヤーのホームとして保存するコマンド。
 */
public final class SetPlHomeCommand extends AbstractHomeCommand {
    /**
     * プレイヤー専用の他人向け保存コマンドを作成する。
     *
     * @param plugin コマンドを所有するプラグイン
     * @param name コマンド名
     */
    public SetPlHomeCommand(EcoHome plugin, String name) { super(plugin, name, true, false, false); }

    /**
     * 指定された対象のホームとして現在位置の保存を依頼する。
     *
     * @param sender コマンド実行者
     * @param args プレイヤー名とホーム名を含む引数
     * @return コマンドを処理したことを示すtrue
     */
    @Override
    public boolean worker(CommandSender sender, String[] args) {
        Target target = getTarget(sender, args);
        if (target != null) saveHome(sender, target);
        return true;
    }
}
