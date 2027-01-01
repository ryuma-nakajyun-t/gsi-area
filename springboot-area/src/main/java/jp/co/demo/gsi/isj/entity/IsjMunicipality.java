package jp.co.demo.gsi.isj.entity;

/**
 * 都道府県名と市区町村名を合わせた位置参照情報の自治体選択肢。
 *
 * @param localGovernmentCode 標準地域コード
 * @param prefectureName 都道府県名
 * @param localGovernmentName 市区町村名
 */
public record IsjMunicipality(
                String localGovernmentCode,
                String prefectureName,
                String localGovernmentName) {
}

