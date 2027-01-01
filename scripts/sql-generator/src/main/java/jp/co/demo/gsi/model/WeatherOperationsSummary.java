package jp.co.demo.gsi.model;

import java.time.LocalDateTime;

/**
 * 気象データ運用画面に表示する登録状況の集計値。
 *
 * @param totalDownloads     DBに登録されているファイル数
 * @param latestStationName  最終登録ファイルの観測所名。未登録の場合は {@code null}
 * @param latestDownloadedAt 最終登録日時。未登録の場合は {@code null}
 */
public record WeatherOperationsSummary(
                long totalDownloads,
                String latestStationName,
                LocalDateTime latestDownloadedAt) {
}

