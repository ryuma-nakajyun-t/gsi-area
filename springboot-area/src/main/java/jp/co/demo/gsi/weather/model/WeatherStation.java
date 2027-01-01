package jp.co.demo.gsi.weather.model;

/**
 * 気象庁OBS/DLで利用できる観測所。
 *
 * @param id 気象庁の観測所コード
 * @param name 観測所名
 * @param regionId 所属する地域コード
 */
public record WeatherStation(String id, String name, String regionId) {
}

