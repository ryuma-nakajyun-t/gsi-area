package jp.co.demo.gsi.service;

/**
 * 指定処理を実行する。
 */
public record WeatherDownload(
                String fileName,
                String contentType,
                byte[] content,
                int requestCount) {
}
