package jp.co.demo.gsi.weather.model;

import java.util.List;

/**
 * 登録済み気象データのページング結果。
 *
 * @param records    表示するデータ
 * @param pageNumber 1始まりの現在のページ番号
 * @param pageSize   1ページあたりの表示件数
 * @param totalCount 検索条件に一致する全件数
 * @param totalPages 総ページ数。結果が0件の場合も1
 */
public record WeatherDownloadPage(
        List<WeatherDownloadRecord> records,
        long pageNumber,
        int pageSize,
        long totalCount,
        long totalPages) {

    /**
     * レコード一覧を不変コピーとして保持する。
     *
     * @param records 表示するデータ
     * @param pageNumber 1始まりの現在のページ番号
     * @param pageSize 1ページあたりの表示件数
     * @param totalCount 検索条件に一致する全件数
     * @param totalPages 総ページ数。結果が0件の場合も1
     */
    public WeatherDownloadPage {
        records = List.copyOf(records);
    }

    /**
     * 現在のページより前にページがあるかを返す。
     *
     * @return 前ページがある場合は {@code true}
     */
    public boolean hasPrevious() {
        return pageNumber > 1;
    }

    /**
     * 現在のページより後にページがあるかを返す。
     *
     * @return 次ページがある場合は {@code true}
     */
    public boolean hasNext() {
        return pageNumber < totalPages;
    }

    /**
     * 現在のページで最初に表示する行の通し番号を返す。
     *
     * @return 1始まりの行番号。結果が0件の場合は0
     */
    public long firstItemNumber() {
        return totalCount == 0 ? 0 : (pageNumber - 1) * pageSize + 1;
    }

    /**
     * 現在のページで最後に表示する行の通し番号を返す。
     *
     * @return 1始まりの行番号。結果が0件の場合は0
     */
    public long lastItemNumber() {
        return Math.min(pageNumber * pageSize, totalCount);
    }
}

