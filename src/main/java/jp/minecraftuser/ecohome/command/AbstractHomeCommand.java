package jp.minecraftuser.ecohome.command;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import jp.minecraftuser.ecoframework.CommandFrame;
import jp.minecraftuser.ecohome.EcoHome;
import jp.minecraftuser.ecohome.data.Home;
import jp.minecraftuser.ecohome.db.HomeStore.HomeStatus;
import jp.minecraftuser.ecohome.util.EcoUuidLookup;
import jp.minecraftuser.ecohome.util.HomeLimits;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;

/**
 * ホームコマンド共通の引数解析と保存・表示・テレポート処理。
 */
public abstract class AbstractHomeCommand extends CommandFrame {
    /** コマンドを所有するプラグイン。 */
    protected final EcoHome plugin;
    /** 他人のホームを対象とするコマンドかどうか。 */
    private final boolean other;

    /**
     * 対象が他人かどうかと、コンソール・コマンドブロックからの実行可否を設定する。
     *
     * @param plugin コマンドを所有するプラグイン
     * @param name コマンド名
     * @param other 他人のホームを対象とする場合はtrue
     * @param console コンソールからの実行を許可する場合はtrue
     * @param block コマンドブロックからの実行を許可する場合はtrue
     */
    protected AbstractHomeCommand(EcoHome plugin, String name, boolean other, boolean console, boolean block) {
        super(plugin, name);
        this.plugin = plugin;
        this.other = other;
        setAuthConsole(console);
        setAuthBlock(block);
    }

    /**
     * コマンド名に対応する権限ノードを返す。
     *
     * @return {@code ecohome.}を接頭辞とする権限ノード
     */
    @Override
    public String getPermissionString() {
        return "ecohome." + name;
    }

    /**
     * 操作対象の所有者、正規化済みホーム名、およびオンライン状態。
     *
     * @param uuid 所有者のUUID
     * @param playerName 表示用プレイヤー名
     * @param homeName 小文字に正規化したホーム名。名前なしの場合は空文字列
     * @param online オンラインの所有者。オフラインの場合はnull
     */
    protected record Target(UUID uuid, String playerName, String homeName, Player online) {
        /**
         * 所有者と、指定されていればホーム名を表示用にまとめる。
         *
         * @return 表示用のホームの説明
         */
        String description() {
            return playerName + " のホーム" + (homeName.isEmpty() ? "" : " " + homeName);
        }

        /**
         * 表示用のホームの説明に助詞を付ける。
         *
         * @param particle ホームに続ける助詞
         * @return 助詞を含む表示用の説明
         */
        String withParticle(String particle) {
            return description() + (homeName.isEmpty() ? "" : " ") + particle;
        }
    }

    /**
     * 引数と権限を検証し、操作対象を解決する。
     *
     * @param sender コマンド実行者
     * @param args コマンド引数
     * @return 解決した対象。検証や検索に失敗した場合は通知してnull
     */
    protected Target getTarget(CommandSender sender, String[] args) {
        if (!checkRange(sender, args, other ? 1 : 0, other ? 2 : 1)) return null;
        if (!sender.hasPermission(getPermissionString())) {
            message(sender, "権限がありません。");
            return null;
        }
        // 他人のホームでは先頭引数がプレイヤー名、それ以外ではホーム名になる。
        String key = (args.length > (other ? 1 : 0) ? args[other ? 1 : 0] : "").toLowerCase(Locale.ROOT);
        if (!validHomeName(key)) {
            message(sender, "設定名は空白・制御文字・§を除く32文字以内で指定してください。");
            return null;
        }
        OfflinePlayer owner;
        if (other) {
            owner = findKnownPlayer(args[0]);
            if (owner == null) {
                message(sender, "プレイヤーが見つかりません。サーバーに参加したことのある名前を指定してください。");
                return null;
            }
        } else if (sender instanceof Player) {
            owner = (Player) sender;
        } else {
            message(sender, "コンソールに自分のホームはありません。/infoplhome <Player名> [設定名] を使用してください。");
            return null;
        }
        UUID uuid = owner.getUniqueId();
        String playerName = owner.getName();
        // 名前を取得できない場合は、他人対象なら入力名、自分対象ならUUIDを表示名に使う。
        String fallbackName = other ? args[0] : uuid.toString();
        if (playerName == null) playerName = fallbackName;
        return new Target(uuid, playerName, key, owner.getPlayer());
    }

    /**
     * 空名を許可し、空白・制御文字・書式文字を含まない32コードポイント以内か判定する。
     *
     * @param name 検証するホーム名
     * @return 有効な名前の場合はtrue
     */
    public static boolean validHomeName(String name) {
        // 補助文字も1文字として数えるため、UTF-16の長さではなくコードポイントを使う。
        return name.codePointCount(0, name.length()) <= 32
                && name.codePoints().noneMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c)
                        || Character.isISOControl(c) || c == '§');
    }

    /**
     * 実行者の現在位置を対象者のホームとして非同期保存する。
     *
     * @param sender コマンド実行者
     * @param target ホームの保存対象
     */
    protected void saveHome(CommandSender sender, Target target) {
        if (!(sender instanceof Player player) || !player.isOnline()) {
            message(sender, "このコマンドはオンラインプレイヤーのみ実行できます。");
            return;
        }
        Location loc = player.getLocation();
        World currentWorld = loc.getWorld();
        if (currentWorld == null) {
            message(sender, "現在位置のワールドを取得できません。");
            return;
        }
        Home home = new Home(currentWorld.getName(), loc.getX(), loc.getY(), loc.getZ(), loc.getYaw(), loc.getPitch());
        // Bukkitの情報はメインスレッドで取得し、対象者がオフラインなら設定上限を使う。
        Player onlineTarget = target.online();
        Collection<PermissionAttachmentInfo> permissions = onlineTarget != null && onlineTarget.isOnline()
                ? onlineTarget.getEffectivePermissions() : Collections.emptyList();
        int total = HomeLimits.limit(permissions, "ecohome.limit.total.", plugin.getDefaultConfig().getInt("limits.total"));
        int world = HomeLimits.worldLimit(permissions, home.world(), plugin.getDefaultConfig().getInt("limits.per-world"));
        plugin.submit(sender, db -> db.save(target.uuid(), target.homeName(), home, total, world), result -> {
            switch (result) {
                case SAVED -> {
                    plugin.addHomeName(target.uuid(), target.homeName());
                    message(sender, target.withParticle("を") + "保存しました。");
                }
                case TOTAL_LIMIT -> message(sender, "サーバー全体のホーム数の上限（" + total + "）に達しています。");
                case WORLD_LIMIT -> message(sender, "ワールドのホーム数の上限（" + world + "）に達しています。");
            }
        });
    }

    /**
     * 対象ホームを非同期で削除し、結果を通知する。
     *
     * @param sender コマンド実行者
     * @param target 削除対象のホーム
     */
    protected void deleteHome(CommandSender sender, Target target) {
        plugin.submit(sender, db -> db.delete(target.uuid(), target.homeName()), deleted -> {
            if (deleted) {
                plugin.removeHomeName(target.uuid(), target.homeName());
                message(sender, target.withParticle("を") + "削除しました。");
            } else {
                missing(sender, target);
            }
        });
    }

    /**
     * 対象ホームを非同期検索し、結果を実行者に表示する。
     *
     * @param sender コマンド実行者
     * @param target 表示するホームの対象
     */
    protected void showHome(CommandSender sender, Target target) {
        if (!other && sender instanceof Player player) {
            World currentWorld = player.getWorld();
            Collection<PermissionAttachmentInfo> permissions = player.getEffectivePermissions();
            int totalLimit = HomeLimits.limit(permissions, "ecohome.limit.total.",
                    plugin.getDefaultConfig().getInt("limits.total"));
            int worldLimit = HomeLimits.worldLimit(permissions, currentWorld.getName(),
                    plugin.getDefaultConfig().getInt("limits.per-world"));
            plugin.submit(sender,
                    db -> db.getHomeStatus(target.uuid(), target.homeName(), currentWorld.getName()),
                    status -> showPersonalHomeStatus(sender, target, currentWorld.getName(), status,
                            totalLimit, worldLimit));
            return;
        }
        plugin.submit(sender, db -> db.find(target.uuid(), target.homeName()), home -> {
            if (home == null) {
                missing(sender, target);
            } else {
                message(sender, target.description() + ": World=" + home.world()
                        + " X=" + home.x() + " Y=" + home.y() + " Z=" + home.z()
                        + " Yaw=" + home.yaw() + " Pitch=" + home.pitch());
            }
        });
    }

    /**
     * 自分のホーム情報と、全ワールド・現在ワールド別の設定可能数を見やすく表示する。
     *
     * @param sender 情報の表示先
     * @param target ホーム所有者とホーム名
     * @param currentWorld 表示時点で実行者がいるワールド
     * @param status ホーム情報とDB上のホーム件数
     * @param totalLimit 全ワールド合計の上限
     * @param worldLimit 現在ワールドの上限
     */
    private void showPersonalHomeStatus(CommandSender sender, Target target, String currentWorld,
                                        HomeStatus status, int totalLimit, int worldLimit) {
        message(sender, "§6━━ ホーム情報 ━━");
        message(sender, "§7プレイヤー: §f" + target.playerName());
        if (!target.homeName().isEmpty()) message(sender, "§7ホーム名: §f" + target.homeName());
        Home home = status.home();
        if (home == null) {
            message(sender, "§7保存先: §c未登録");
        } else {
            message(sender, "§7保存先ワールド: §f" + home.world());
            message(sender, String.format(Locale.ROOT,
                    "§7座標: §fX %.2f  Y %.2f  Z %.2f", home.x(), home.y(), home.z()));
            message(sender, String.format(Locale.ROOT,
                    "§7向き: §fYaw %.1f  Pitch %.1f", home.yaw(), home.pitch()));
        }
        message(sender, "§6ホーム設定可能数");
        message(sender, quotaLine("全ワールド", status.totalHomes(), totalLimit));
        message(sender, quotaLine(currentWorld, status.worldHomes(), worldLimit));
    }

    /**
     * 使用数、上限、残り設定可能数を表示する1行を作成する。
     *
     * @param scope 上限の適用範囲
     * @param used 現在登録済みのホーム数
     * @param limit 設定上限
     * @return 表示用の件数行
     */
    private String quotaLine(String scope, int used, int limit) {
        int remaining = Math.max(0, limit - used);
        return "§7" + scope + ": §f" + used + " / " + limit + " §7(残り " + remaining + " 件)";
    }

    /**
     * 対象ホームを非同期検索し、結果受信後に実行者をテレポートする。
     *
     * @param sender コマンド実行者
     * @param target 移動先となるホームの対象
     */
    protected void teleportHome(CommandSender sender, Target target) {
        plugin.submit(sender, db -> db.find(target.uuid(), target.homeName()), home -> {
            if (home == null) {
                missing(sender, target);
            } else if (sender instanceof Player player && player.isOnline()) {
                World world = plugin.getServer().getWorld(home.world());
                if (world == null) {
                    message(sender, "保存先ワールドが読み込まれていません: " + home.world());
                } else {
                    // 移動が成功した場合だけ、記録した移動元に演出を残す。
                    Location origin = player.getLocation().clone();
                    if (player.teleport(new Location(world, home.x(), home.y(), home.z(), home.yaw(), home.pitch()))) {
                        World originWorld = origin.getWorld();
                        if (originWorld != null) {
                            originWorld.spawnParticle(Particle.PORTAL, origin.clone().add(0, 1, 0), 20, 0.3, 0.7, 0.3, 0.05);
                            originWorld.playSound(origin, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.0f);
                        }
                        // 他プラグインが行き先を変更する場合に備え、移動後の実際の位置を使う。
                        Location arrival = player.getLocation();
                        World arrivalWorld = arrival.getWorld();
                        if (arrivalWorld != null) {
                            arrivalWorld.playSound(arrival, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.0f);
                        }
                        message(sender, target.withParticle("に") + "テレポートしました。");
                    } else {
                        message(sender, "テレポートがキャンセルされました。");
                    }
                }
            }
        });
    }

    /**
     * 対象ホームが存在しないことを通知する。
     *
     * @param sender 通知先
     * @param target 見つからなかったホームの対象
     */
    private void missing(CommandSender sender, Target target) {
        message(sender, target.withParticle("は") + "存在しません。");
    }

    /**
     * オンライン、EcoMQTTのUUID履歴、Bukkitの参加履歴の順でプレイヤーを探す。
     *
     * @param findName 検索するプレイヤー名
     * @return 見つかったプレイヤー。見つからない場合はnull
     */
    private OfflinePlayer findKnownPlayer(String findName) {
        Player onlinePlayer = plugin.getServer().getPlayerExact(findName);
        if (onlinePlayer != null) return onlinePlayer;

        org.bukkit.plugin.Plugin uuidPlugin = plugin.getServer().getPluginManager().getPlugin("EcoMQTTServerLog");
        UUID uuid = EcoUuidLookup.latestUUID(uuidPlugin, findName);
        if (uuid != null) return plugin.getServer().getOfflinePlayer(uuid);

        for (OfflinePlayer offlinePlayer : plugin.getServer().getOfflinePlayers()) {
            if (offlinePlayer.getName() != null && offlinePlayer.getName().equalsIgnoreCase(findName)) return offlinePlayer;
        }
        return null;
    }

    /**
     * EcoHomeの接頭辞を付けて実行者へメッセージを送る。
     *
     * @param sender 通知先
     * @param text 接頭辞を除くメッセージ本文
     */
    protected void message(CommandSender sender, String text) {
        sender.sendMessage("§e[EcoHome] §r" + text);
    }

    /**
     * 他人を対象にするコマンドの第1引数に、可視のオンラインプレイヤーを補完する。
     *
     * @param sender コマンド実行者
     * @param cmd 補完対象のコマンド
     * @param label 入力されたコマンド名
     * @param args 入力途中の引数
     * @return 入力に一致する補完候補
     */
    @Override
    protected List<String> getTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> result = new ArrayList<>();
        if (other && args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            for (Player player : plugin.getServer().getOnlinePlayers()) {
                if (sender instanceof Player && !((Player) sender).canSee(player)) continue;
                if (player.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) result.add(player.getName());
            }
        }
        if ((name.equals("home") || name.equals("delhome") || name.equals("infohome"))
                && args.length == 1 && sender instanceof Player player) {
            addHomeNameCompletions(result, plugin.getHomeNames(player.getUniqueId()), args[0]);
        } else if ((name.equals("plhome") || name.equals("delplhome") || name.equals("infoplhome"))
                && args.length == 2) {
            OfflinePlayer owner = findKnownPlayer(args[0]);
            if (owner != null) addHomeNameCompletions(result, plugin.getHomeNames(owner.getUniqueId()), args[1]);
        }
        return result;
    }

    /**
     * 入力中の接頭辞に一致するホーム名を候補へ追加する。
     *
     * @param result 補完候補の出力先
     * @param homeNames 対象者に設定済みのホーム名
     * @param input 入力中の文字列
     */
    private void addHomeNameCompletions(List<String> result, List<String> homeNames, String input) {
        String prefix = input.toLowerCase(Locale.ROOT);
        for (String homeName : homeNames) {
            if (!homeName.isEmpty() && homeName.toLowerCase(Locale.ROOT).startsWith(prefix)) result.add(homeName);
        }
    }
}
