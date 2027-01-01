package jp.co.demo.gsi.weather.model;

/**
 * 気象庁OBS/DLで選択可能な観測地域。
 *
 * @param id 気象庁の地域コード
 * @param name 地域名
 */
public record WeatherRegion(String id, String name) {
}

