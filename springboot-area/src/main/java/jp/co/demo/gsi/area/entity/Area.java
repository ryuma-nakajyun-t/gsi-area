package jp.co.demo.gsi.area.entity;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 画面表示・検索に使う都道府県、市区町村の面積データ。
 *
 * @param localGovernmentCode 標準地域コード
 * @param prefectureCode 都道府県コード
 * @param prefectureName 都道府県名
 * @param unitType データ区分（都道府県または市区町村）
 * @param unitName 都道府県名または市区町村名
 * @param areaKm2 面積（平方キロメートル）
 * @param areaNote 面積に付随する備考
 * @param surveyDate 面積調査日
 * @param sourceName 出典名
 * @param sourceUrl 出典PDFのURL
 * @param reportRow 履歴スナップショットの報告書行番号。現行データでは {@code null}
 */
public record Area(
        String localGovernmentCode,
        int prefectureCode,
        String prefectureName,
        String unitType,
        String unitName,
        BigDecimal areaKm2,
        String areaNote,
        LocalDate surveyDate,
        String sourceName,
        String sourceUrl,
        Integer reportRow) {
}
