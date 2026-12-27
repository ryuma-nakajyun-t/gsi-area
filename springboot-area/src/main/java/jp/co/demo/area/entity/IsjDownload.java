package jp.co.demo.area.entity;

import java.time.LocalDateTime;

public record IsjDownload(
                long id,
                String sourceUrl,
                String surveyYear,
                String level,
                String prefectureCode,
                String status,
                String sourceFileName,
                int importedCount,
                String errorMessage,
                LocalDateTime startedAt,
                LocalDateTime finishedAt) {
}
