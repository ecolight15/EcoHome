package jp.minecraftuser.ecohome.data;

/**
 * ワールド名、座標、向きからなる保存済みホーム位置。
 *
 * @param world ワールド名
 * @param x X座標
 * @param y Y座標
 * @param z Z座標
 * @param yaw 水平方向の向き
 * @param pitch 垂直方向の向き
 */
public record Home(String world, double x, double y, double z, float yaw, float pitch) {
}

