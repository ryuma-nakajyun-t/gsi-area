package jp.co.demo.gsi.weather.model;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/**
 * 気象データの取得・アップロードに使う期間と気象項目を保持するフォーム。
 */
public class WeatherDownloadForm {

    private static final ZoneId JAPAN_TIME = ZoneId.of("Asia/Tokyo");
    private static final LocalDate EARLIEST_TOKYO_DATA = LocalDate.of(1875, 6, 1);

    @NotNull(message = "開始日を入力してください")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startDate = EARLIEST_TOKYO_DATA;

    @NotNull(message = "終了日を入力してください")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate endDate = LocalDate.now(JAPAN_TIME).minusDays(1);

    @NotEmpty(message = "気象項目を1つ以上選択してください")
    private List<String> elementCodes = WeatherElement.defaults().stream()
            .map(WeatherElement::getCode)
            .collect(ArrayList::new, ArrayList::add, ArrayList::addAll);

    @AssertTrue(message = "開始日は終了日以前にしてください")
    /**
     * 開始日が終了日以前か、未入力の日付がない場合に有効と判定する。
     *
     * @return 日付範囲が有効、または日付未入力のため別制約で検証する場合は {@code true}
     */
    public boolean isDateRangeValid() {
        return startDate == null || endDate == null || !startDate.isAfter(endDate);
    }

    /**
     * 取得期間の開始日を返す。
     *
     * @return 開始日
     */
    public LocalDate getStartDate() {
        return startDate;
    }

    /**
     * 取得期間の開始日を設定する。
     *
     * @param startDate 開始日
     */
    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    /**
     * 取得期間の終了日を返す。
     *
     * @return 終了日
     */
    public LocalDate getEndDate() {
        return endDate;
    }

    /**
     * 取得期間の終了日を設定する。
     *
     * @param endDate 終了日
     */
    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    /**
     * 選択された気象項目コードを返す。
     *
     * @return 気象庁の項目コード一覧
     */
    public List<String> getElementCodes() {
        return elementCodes;
    }

    /**
     * 取得対象の気象項目コード一覧を設定する。
     *
     * @param elementCodes 気象庁の項目コード一覧
     */
    public void setElementCodes(List<String> elementCodes) {
        this.elementCodes = elementCodes;
    }

    /**
     * 東京観測所のデータ取得開始可能日（1875年6月1日）を返す。
     *
     * @return 東京の最古データ日
     */
    public static LocalDate earliestTokyoData() {
        return EARLIEST_TOKYO_DATA;
    }

    /**
     * 気象庁から取得可能な最新日として日本時間の前日を返す。
     *
     * @return 日本時間の前日
     */
    public static LocalDate latestAvailableDate() {
        return LocalDate.now(JAPAN_TIME).minusDays(1);
    }
}

