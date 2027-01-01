package jp.co.demo.gsi.area.model;

/**
 * 面積登録用SQLの生成結果を保持する。
 *
 * @param fileName ダウンロード時に使用する登録用SQLファイル名
 * @param content 生成されたUTF-8のMySQL登録用SQL本文
 * @param rowCount SQLへ登録対象として含めた面積レコード件数
 * @param csvUrl 解析した国土地理院の面積CSVの取得元URL
 */
public record GeneratedSql(String fileName, String content, int rowCount, String csvUrl) {
}

