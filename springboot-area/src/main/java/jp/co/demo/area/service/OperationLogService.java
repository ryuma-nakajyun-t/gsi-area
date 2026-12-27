package jp.co.demo.area.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import jp.co.demo.area.entity.IsjDownload;
import jp.co.demo.gsi.model.WeatherDownloadRecord;
import jp.co.demo.gsi.service.WeatherCsvRepository;
import jp.co.demo.gsi.service.WeatherDatabaseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

/**
 * 位置参照情報と気象データの登録履歴をまとめて操作ログとして提供する。
 */
@Service
public class OperationLogService {
    private static final Logger LOGGER = LoggerFactory.getLogger(OperationLogService.class);
    private static final int PAGE_SIZE = 25;

    private final IsjService isjService;
    private final WeatherCsvRepository weatherCsvRepository;

    /**
     * 2種類の登録履歴を読むサービスを設定する。
     *
     * @param isjService 位置参照情報の履歴サービス
     * @param weatherCsvRepository 気象データ登録履歴のリポジトリ
     */
    public OperationLogService(
            IsjService isjService,
            WeatherCsvRepository weatherCsvRepository) {
        this.isjService = isjService;
        this.weatherCsvRepository = weatherCsvRepository;
    }

    /**
     * システムと処理状態で絞り込んだ、日時降順の操作ログページを返す。
     *
     * @param systemFilter all、isj、weatherのいずれか
     * @param statusFilter all、success、failure、runningのいずれか
     * @param requestedPage 1始まりのページ番号
     * @return ログ、ページ情報、各データソースの参照エラー
     */
    public OperationLogPage findPage(
            String systemFilter, String statusFilter, long requestedPage) {
        validateFilters(systemFilter, statusFilter, requestedPage);

        List<OperationLogEntry> entries = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        if (!"weather".equals(systemFilter)) {
            try {
                isjService.findDownloads().stream()
                        .map(OperationLogService::fromIsjDownload)
                        .forEach(entries::add);
            } catch (DataAccessException exception) {
                LOGGER.error("Could not read position-reference operation history", exception);
                warnings.add("位置参照情報の履歴をDBから読み込めませんでした。");
            }
        }
        if (!"isj".equals(systemFilter)) {
            try {
                weatherCsvRepository.findRecent().stream()
                        .map(OperationLogService::fromWeatherDownload)
                        .forEach(entries::add);
            } catch (IllegalStateException exception) {
                LOGGER.warn("Weather database is not configured for the operation log.");
                warnings.add("気象データのDB接続設定がありません。");
            } catch (WeatherDatabaseException exception) {
                LOGGER.error("Could not read weather operation history", exception);
                warnings.add("気象データの履歴をDBから読み込めませんでした。");
            }
        }

        List<OperationLogEntry> filtered = entries.stream()
                .filter(entry -> "all".equals(statusFilter)
                        || statusFilter.equals(entry.statusKey()))
                .sorted(Comparator.comparing(
                        OperationLogEntry::occurredAt,
                        Comparator.nullsLast(Comparator.<LocalDateTime>reverseOrder())))
                .toList();
        long totalCount = filtered.size();
        long totalPages = Math.max(1, (totalCount + PAGE_SIZE - 1) / PAGE_SIZE);
        long pageNumber = Math.min(requestedPage, totalPages);
        int firstIndex = (int) ((pageNumber - 1) * PAGE_SIZE);
        int lastIndex = Math.min(firstIndex + PAGE_SIZE, filtered.size());

        return new OperationLogPage(
                filtered.subList(firstIndex, lastIndex),
                pageNumber,
                PAGE_SIZE,
                totalCount,
                totalPages,
                systemFilter,
                statusFilter,
                warnings);
    }

    private static void validateFilters(
            String systemFilter, String statusFilter, long requestedPage) {
        if (!List.of("all", "isj", "weather").contains(systemFilter)) {
            throw new IllegalArgumentException("参照元の選択値が正しくありません。");
        }
        if (!List.of("all", "success", "failure", "running").contains(statusFilter)) {
            throw new IllegalArgumentException("状態の選択値が正しくありません。");
        }
        if (requestedPage < 1) {
            throw new IllegalArgumentException("ページ番号は1以上で指定してください。");
        }
    }

    private static OperationLogEntry fromIsjDownload(IsjDownload download) {
        String normalizedStatus = Objects.toString(download.status(), "")
                .toUpperCase(Locale.ROOT);
        String statusKey = switch (normalizedStatus) {
            case "DONE", "SUCCESS" -> "success";
            case "FAILED", "ERROR" -> "failure";
            case "RUNNING", "QUEUED" -> "running";
            default -> "running";
        };
        String statusLabel = switch (statusKey) {
            case "success" -> "完了";
            case "failure" -> "失敗";
            default -> "処理中";
        };
        String level = "gaiku".equals(download.level()) ? "街区" : "大字・町丁目";
        String prefecture = download.prefectureCode() == null
                ? "全国" : "都道府県コード " + download.prefectureCode();
        String detail = download.surveyYear() + " / " + level + " / " + prefecture
                + " / 登録 " + download.importedCount() + " 件";
        String fileName = download.sourceFileName() == null
                ? download.sourceUrl() : download.sourceFileName();

        return new OperationLogEntry(
                download.startedAt(),
                "isj",
                "位置参照情報",
                "ZIP取得・登録",
                statusKey,
                statusLabel,
                detail,
                fileName,
                Objects.toString(download.errorMessage(), ""));
    }

    private static OperationLogEntry fromWeatherDownload(WeatherDownloadRecord download) {
        String detail = download.stationName() + " (" + download.stationCode() + ") / "
                + download.startDate() + " ～ " + download.endDate()
                + " / 項目 " + download.elementCodes();
        return new OperationLogEntry(
                download.downloadedAt(),
                "weather",
                "気象データ",
                "データ登録",
                "success",
                "登録済み",
                detail,
                download.fileName(),
                "");
    }

    /**
     * 画面表示用に正規化した操作履歴の1行。
     *
     * @param occurredAt 操作開始または登録日時
     * @param systemKey 絞り込み用のシステム識別子
     * @param systemLabel 画面表示するシステム名
     * @param action 実行内容
     * @param statusKey 絞り込み用の状態識別子
     * @param statusLabel 画面表示する状態
     * @param detail 条件や登録内容
     * @param fileName 取得したファイル名またはURL
     * @param errorMessage 失敗時のエラー内容
     */
    public record OperationLogEntry(
            LocalDateTime occurredAt,
            String systemKey,
            String systemLabel,
            String action,
            String statusKey,
            String statusLabel,
            String detail,
            String fileName,
            String errorMessage) {
    }

    /**
     * 操作ログ一覧とページ情報。
     *
     * @param entries 現在ページのログ行
     * @param pageNumber 現在ページ番号
     * @param pageSize 1ページの表示件数
     * @param totalCount 絞り込み結果件数
     * @param totalPages ページ総数
     * @param systemFilter 適用中のシステム絞り込み
     * @param statusFilter 適用中の状態絞り込み
     * @param warnings 履歴ソースから読み込めなかった場合の説明
     */
    public record OperationLogPage(
            List<OperationLogEntry> entries,
            long pageNumber,
            int pageSize,
            long totalCount,
            long totalPages,
            String systemFilter,
            String statusFilter,
            List<String> warnings) {
        public OperationLogPage {
            entries = List.copyOf(entries);
            warnings = List.copyOf(warnings);
        }

        public boolean hasPrevious() {
            return pageNumber > 1;
        }

        public boolean hasNext() {
            return pageNumber < totalPages;
        }

        public long firstItemNumber() {
            return totalCount == 0 ? 0 : (pageNumber - 1) * pageSize + 1;
        }

        public long lastItemNumber() {
            return Math.min(pageNumber * pageSize, totalCount);
        }
    }
}
