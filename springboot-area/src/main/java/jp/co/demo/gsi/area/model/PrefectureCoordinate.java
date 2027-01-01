package jp.co.demo.gsi.area.model;

/**
 * 都道府県の代表地点と座標。
 *
 * @param prefectureCode 都道府県コード
 * @param prefectureName 都道府県名
 * @param cityName 代表地点の市区名
 * @param latitudeDms 緯度（度分秒）
 * @param longitudeDms 経度（度分秒）
 * @param latitudeDecimal 緯度（十進数）
 * @param longitudeDecimal 経度（十進数）
 */
public record PrefectureCoordinate(
        int prefectureCode,
        String prefectureName,
        String cityName,
        String latitudeDms,
        String longitudeDms,
        double latitudeDecimal,
        double longitudeDecimal) {
}
