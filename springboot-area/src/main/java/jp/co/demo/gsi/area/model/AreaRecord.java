package jp.co.demo.gsi.area.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * SQLへ出力する都道府県または市区町村の面積データ。
 *
 * @param localGovernmentCode 標準地域コード
 * @param prefectureCode      都道府県コード（1〜47）
 * @param unitType            レコード区分
 * @param unitName            都道府県名または市区町村名
 * @param areaKm2             面積（平方キロメートル）
 * @param areaNote            国土地理院の備考。備考がない場合は {@code null}
 * @param surveyDate          面積調査日
 * @param sourceName          出典名
 * @param sourceUrl           出典PDFのURL
 * @param createdBy           登録ユーザー
 * @param updatedBy           更新ユーザー
 */
public record AreaRecord(
                String localGovernmentCode,
                int prefectureCode,
                String unitType,
                String unitName,
                BigDecimal areaKm2,
                String areaNote,
                LocalDate surveyDate,
                String sourceName,
                String sourceUrl,
                String createdBy,
                String updatedBy) {
}

