package jp.minecraftuser.ecohome.command;

import jp.minecraftuser.ecohome.EcoHome;
import org.bukkit.command.CommandSender;

/**
 * 指定プレイヤーのホームに実行者をテレポートするコマンド。
 */
public final class PlHomeCommand extends AbstractHomeCommand {
    /**
     * プレイヤー専用の他人向けテレポートコマンドを作成する。
     *
     * @param plugin コマンドを所有するプラグイン
     * @param name コマンド名
     */
    public PlHomeCommand(EcoHome plugin, String name) { super(plugin, name, true, false, false); }

    /**
     * 指定された対象のホームへのテレポートを依頼する。
     *
     * @param sender コマンド実行者
     * @param args プレイヤー名とホーム名を含む引数
     * @return コマンドを処理したことを示すtrue
     */
    @Override
    public boolean worker(CommandSender sender, String[] args) {
        Target target = getTarget(sender, args);
        if (target != null) teleportHome(sender, target);
        return true;
    }
}
