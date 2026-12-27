package jp.co.demo.gsi.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import jp.co.demo.gsi.model.AreaRecord;
import org.junit.jupiter.api.Test;

class GsiAreaCsvParserTest {

    private static final LocalDate SURVEY_DATE = LocalDate.of(2026, 7, 1);

    private final GsiAreaCsvParser parser = new GsiAreaCsvParser();

    @Test
    void parsesPrefectureAndMunicipalityRowsButSkipsGroupTotals() throws Exception {
        String csv = sampleCsv();

        List<AreaRecord> records = parser.parse(
                csv, SURVEY_DATE, "test-source", "https://example.test/area.pdf", "master");

        assertEquals(4, records.size());
        assertEquals("PREFECTURE", records.get(0).unitType());
        assertEquals(2, records.get(0).prefectureCode());
        assertEquals("青森県", records.get(0).unitName());
        assertEquals("MUNICIPALITY", records.get(1).unitType());
        assertEquals("青森市", records.get(1).unitName());
        assertEquals(1, records.get(2).prefectureCode());
        assertEquals("北海道", records.get(2).unitName());
        assertEquals("札幌市", records.get(3).unitName());
        assertEquals("（参考値）", records.get(3).areaNote());
    }

    @Test
    void detectsWhetherCsvContainsRequestedDate() throws Exception {
        assertTrue(parser.containsSurveyDate(sampleCsv(), SURVEY_DATE));
        assertFalse(parser.containsSurveyDate(sampleCsv(), LocalDate.of(2026, 10, 1)));
    }

    @Test
    void failsForRowsWithMissingArea() {
        String csv = sampleCsv().replace("1121.26", "");

        assertThrows(IllegalArgumentException.class, () -> parser.parse(
                csv, SURVEY_DATE, "test-source", "https://example.test/area.pdf", "master"));
    }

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
