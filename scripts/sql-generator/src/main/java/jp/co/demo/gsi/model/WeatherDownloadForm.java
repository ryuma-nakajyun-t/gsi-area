package jp.co.demo.gsi.model;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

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
     * 指定処理を実行する。
     */
    public boolean isDateRangeValid() {
        return startDate == null || endDate == null || !startDate.isAfter(endDate);
    }

    /**
     * Retrieves the requested content.
     */
    public LocalDate getStartDate() {
        return startDate;
    }

    /**
     * 指定された値を設定する。
     */
    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    /**
     * Retrieves the requested content.
     */
    public LocalDate getEndDate() {
        return endDate;
    }

    /**
     * 指定された値を設定する。
     */
    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    /**
     * Retrieves the requested content.
     */
    public List<String> getElementCodes() {
        return elementCodes;
    }

    /**
     * 指定された値を設定する。
     */
    public void setElementCodes(List<String> elementCodes) {
        this.elementCodes = elementCodes;
    }

    /**
     * 指定処理を実行する。
     */
    public static LocalDate earliestTokyoData() {
        return EARLIEST_TOKYO_DATA;
    }

    /**
     * 指定処理を実行する。
     */
    public static LocalDate latestAvailableDate() {
        return LocalDate.now(JAPAN_TIME).minusDays(1);
    }
}

