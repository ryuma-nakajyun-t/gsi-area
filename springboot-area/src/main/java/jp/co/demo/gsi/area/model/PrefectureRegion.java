package jp.co.demo.gsi.area.model;

import java.util.Set;

/**
 * 日本の8地方区分と所属する都道府県コード。
 */
public enum PrefectureRegion {
    HOKKAIDO("北海道地方", 1),
    TOHOKU("東北地方", 2, 3, 4, 5, 6, 7),
    KANTO("関東地方", 8, 9, 10, 11, 12, 13, 14),
    CHUBU("中部地方", 15, 16, 17, 18, 19, 20, 21, 22, 23),
    KINKI("近畿地方", 24, 25, 26, 27, 28, 29, 30),
    CHUGOKU("中国地方", 31, 32, 33, 34, 35),
    SHIKOKU("四国地方", 36, 37, 38, 39),
    KYUSHU_OKINAWA("九州・沖縄地方", 40, 41, 42, 43, 44, 45, 46, 47);

    private final String label;
    private final Set<Integer> prefectureCodes;

    PrefectureRegion(String label, Integer... prefectureCodes) {
        this.label = label;
        this.prefectureCodes = Set.of(prefectureCodes);
    }

    public String getLabel() {
        return label;
    }

    public boolean includes(int prefectureCode) {
        return prefectureCodes.contains(prefectureCode);
    }
}
