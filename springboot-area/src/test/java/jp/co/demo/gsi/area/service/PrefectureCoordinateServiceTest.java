package jp.co.demo.gsi.area.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.util.List;

import jp.co.demo.gsi.area.model.PrefectureCoordinate;
import org.junit.jupiter.api.Test;

class PrefectureCoordinateServiceTest {

    private final PrefectureCoordinateService service = new PrefectureCoordinateService();

    /**
     * 入力内容を読み取る。
     */
    @Test
    void readsBundledCoordinatesAndConvertsDmsToDecimal() throws IOException {
        // 事前準備
        // 実行
        List<PrefectureCoordinate> coordinates = service.findAll();

        // 検証
        assertEquals(47, coordinates.size());
        PrefectureCoordinate hokkaido = coordinates.get(0);
        
        // 検証
        assertEquals(1, hokkaido.prefectureCode());
        
        // 検証
        assertEquals("北海道", hokkaido.prefectureName());
        
        // 検証
        assertEquals(43.064444, hokkaido.latitudeDecimal(), 0.000001);
        
        // 検証
        assertEquals(141.346944, hokkaido.longitudeDecimal(), 0.000001);
    }

    /**
     * 指定処理を実行する。
     */
    @Test
    void rejectsDmsValuesWithOutOfRangeMinutesOrSeconds() {
        // 事前準備
        // 検証
        assertThrows(IllegalArgumentException.class,
                () -> PrefectureCoordinateService.parseDms("35°60′00″"));
        // 検証
        assertThrows(IllegalArgumentException.class,
                () -> PrefectureCoordinateService.parseDms("35°00′60″"));
    }
}

