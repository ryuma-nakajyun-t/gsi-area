package jp.co.demo.gsi.service;

public record WeatherDownload(
                String fileName,
                String contentType,
                byte[] content,
                int requestCount) {
}
