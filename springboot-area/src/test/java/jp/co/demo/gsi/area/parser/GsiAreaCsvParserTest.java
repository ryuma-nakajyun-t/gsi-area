package jp.co.demo.gsi.area.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import jp.co.demo.gsi.area.model.AreaRecord;
import org.junit.jupiter.api.Test;

class GsiAreaCsvParserTest {

    private static final LocalDate SURVEY_DATE = LocalDate.of(2026, 7, 1);

    private final GsiAreaCsvParser parser = new GsiAreaCsvParser();

    /**
     * 入力内容を解析する。
     */
    @Test
    void parsesPrefectureAndMunicipalityRowsButSkipsGroupTotals() throws Exception {
        // 事前準備
        // 実行
        String csv = sampleCsv();

        List<AreaRecord> records = parser.parse(
                csv, SURVEY_DATE, "test-source", "https://example.test/area.pdf", "master");

        // 検証
        assertEquals(4, records.size());
        // 検証
        assertEquals("PREFECTURE", records.get(0).unitType());
        // 検証
        assertEquals(2, records.get(0).prefectureCode());
        // 検証
        assertEquals("青森県", records.get(0).unitName());
        // 検証
        assertEquals("MUNICIPALITY", records.get(1).unitType());
        // 検証
        assertEquals("青森市", records.get(1).unitName());
        
        // 検証
        assertEquals(1, records.get(2).prefectureCode());
        
        // 検証
        assertEquals("北海道", records.get(2).unitName());
        
        // 検証
        assertEquals("札幌市", records.get(3).unitName());
        
        // 検証
        assertEquals("（参考値）", records.get(3).areaNote());
    }

    /**
     * 指定処理を実行する。
     */
    @Test
    void detectsWhetherCsvContainsRequestedDate() throws Exception {
        // 事前準備
        
        // 検証
        assertTrue(parser.containsSurveyDate(sampleCsv(), SURVEY_DATE));
        
        // 検証
        assertFalse(parser.containsSurveyDate(sampleCsv(), LocalDate.of(2026, 10, 1)));
    }

    /**
     * 指定処理を実行する。
     */
    @Test
    void failsForRowsWithMissingArea() {
        // 事前準備
        // 実行
        String csv = sampleCsv().replace("1121.26", "");

        
        // 検証
        assertThrows(IllegalArgumentException.class, () -> parser.parse(
                csv, SURVEY_DATE, "test-source", "https://example.test/area.pdf", "master"));
    }

    
    /**
     * テスト用データを生成する。
     */
    private String sampleCsv() {
        return """
                全国都道府県市区町村別面積調,,,,,
                【説明事項】,,,,,
                説明,,,,,
                説明,,,,,
                標準地域コード,都道府県,郡･支庁･振興局等,市区町村,令和8年7月1日(k㎡),令和8年7月1日備考
                全国面積,,,,377973.68,
                2000,青森県,,,9645.64,
                2201,青森県,東青地域,青森市,824.61,
                1000,北海道,,,83422.23,
                ,北海道(市部),,,18532.38,（参考値）
                1100,北海道,石狩振興局,札幌市,1121.26,（参考値）
                1300,北海道,石狩振興局,,3540.06,
                """;
    }
}

