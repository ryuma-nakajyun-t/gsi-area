package jp.co.demo.gsi.isj.entity;

/**
 * 住所と座標を含む位置参照情報の検索結果。
 *
 * @param id 位置参照情報レコードのID
 * @param surveyYear 整備年度
 * @param level データレベル
 * @param prefectureCode 都道府県コード
 * @param prefectureName 都道府県名
 * @param localGovernmentCode 標準地域コード
 * @param localGovernmentName 市区町村名
 * @param address 大字・町丁目、街区等を連結した住所表示
 * @param latitude 緯度
 * @param longitude 経度
 * @param sourceFileName インポート元ファイル名
 */
public record IsjAddress(
        long id,
        String surveyYear,
        String level,
        String prefectureCode,
        String prefectureName,
        String localGovernmentCode,
        String localGovernmentName,
        String address,
        java.math.BigDecimal latitude,
        java.math.BigDecimal longitude,
        String sourceFileName) {
}
