package jp.co.demo.gsi.area.model;

/**
 * 都道府県代表地点一覧で使用するソート項目。
 */
public enum PrefectureCoordinateSort {
    PREFECTURE_CODE,
    PREFECTURE_NAME,
    CITY_NAME,
    LATITUDE,
    LONGITUDE;

    public enum Direction {
        ASC,
        DESC
    }
}
