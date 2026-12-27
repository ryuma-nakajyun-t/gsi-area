package jp.co.demo.area.entity;

import java.math.BigDecimal;
import java.time.LocalDate;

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
