package jp.co.demo.gsi.weather.model;

import java.util.Arrays;
import java.util.List;

/**
 * 気象庁OBS/DLから取得できる日別気象項目と、そのコード・表示名。
 */
public enum WeatherElement {
    DAILY_MEAN_TEMPERATURE("201", "日平均気温"),
    DAILY_MAX_TEMPERATURE("202", "日最高気温"),
    DAILY_MIN_TEMPERATURE("203", "日最低気温"),
    DAILY_PRECIPITATION("101", "降水量の日合計"),
    DAILY_SUNSHINE("401", "日照時間"),
    DAILY_MEAN_WIND_SPEED("301", "日平均風速"),
    DAILY_MAX_WIND_SPEED("302", "日最大風速"),
    DAILY_MAX_GUST("304", "日最大瞬間風速"),
    DAILY_PREVAILING_WIND_DIRECTION("305", "日最多風向");

    private final String code;
    private final String label;

    WeatherElement(String code, String label) {
        this.code = code;
        this.label = label;
    }

    /**
     * 気象庁OBS/DLの項目コードを返す。
     *
     * @return 気象庁の項目コード
     */
    public String getCode() {
        return code;
    }

    /**
     * 画面表示用の気象項目名を返す。
     *
     * @return 日本語の項目名
     */
    public String getLabel() {
        return label;
    }

    /**
     * ダウンロードフォームで既定選択する気象項目を一覧で返す。
     *
     * @return 全気象項目の不変一覧
     */
    public static List<WeatherElement> defaults() {
        return List.of(values());
    }

    /**
     * 気象庁の項目コードに対応する列挙値を返す。
     *
     * @param code 気象庁の項目コード
     * @return 対応する気象項目
     * @throws IllegalArgumentException 未対応のコードの場合
     */
    public static WeatherElement fromCode(String code) {
        return Arrays.stream(values())
                .filter(element -> element.code.equals(code))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("未対応の気象項目です: " + code));
    }
}

