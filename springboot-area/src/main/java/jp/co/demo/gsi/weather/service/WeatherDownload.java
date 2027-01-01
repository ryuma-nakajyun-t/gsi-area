package jp.co.demo.gsi.weather.service;

/**
 * 気象庁から取得またはアップロードされたファイルの情報。
 *
 * @param fileName ダウンロード時または保存時に使用するファイル名
 * @param contentType ファイルのMIMEタイプ
 * @param content CSVまたはZIP形式のファイル本文
 * @param requestCount 分割取得を行った場合の取得リクエスト件数
 */
public record WeatherDownload(
        String fileName,
        String contentType,
        byte[] content,
        int requestCount) {
}

