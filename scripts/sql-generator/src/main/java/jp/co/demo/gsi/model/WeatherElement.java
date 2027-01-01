package jp.co.demo.gsi.model;

import java.util.Arrays;
import java.util.List;

public enum WeatherElement {
    DAILY_MEAN_TEMPERATURE("201", "日平均気温"),
    DAILY_MAX_TEMPERATURE("202", "日最高気温"),
    DAILY_MIN_TEMPERATURE("203", "日最低気温"),
    DAILY_PRECIPITATION("101", "降水量の日合計"),
    DAILY_SUNSHINE("401", "日照時間"),
    DAILY_MEAN_WIND_SPEED("301", "日平均風速"),
    /**
     * 指定処理を実行する。
     */
    DAILY_MAX_WIND_SPEED("302", "日最大風速"),
    /**
     * 指定処理を実行する。
     */
    DAILY_MAX_GUST("304", "日最大瞬間風速"),
    /**
     * 指定処理を実行する。
     */
    DAILY_PREVAILING_WIND_DIRECTION("305", "日最多風向");

    private final String code;
    private final String label;

    /**
     * インスタンスを初期化する。
     */
    WeatherElement(String code, String label) {
        this.code = code;
        this.label = label;
    }

    /**
     * Retrieves the requested content.
     */
    public String getCode() {
        return code;
    }

    /**
     * Retrieves the requested content.
     */
    public String getLabel() {
        return label;
    }

    /**
     * 指定処理を実行する。
     */
    public static List<WeatherElement> defaults() {
        return List.of(values());
    }

    /**
     * 指定処理を実行する。
     */
    public static WeatherElement fromCode(String code) {
        return Arrays.stream(values())
                .filter(element -> element.code.equals(code))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("未対応の気象項目です: " + code));
    }
}

