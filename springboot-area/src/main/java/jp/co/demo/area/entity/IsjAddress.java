package jp.co.demo.area.entity;

public record IsjAddress(
        long id,
        String surveyYear,
        String level,
        String prefectureCode,
        String prefectureName,
        String localGovernmentCode,
        String localGovernmentName,
        String address,
        java.math.BigDecimal latitude,
        java.math.BigDecimal longitude,
        String sourceFileName) {
}
