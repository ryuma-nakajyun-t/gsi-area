package jp.co.demo.gsi.controller;

import java.time.LocalDate;

import jp.co.demo.gsi.model.WeatherDownloadPage;
import jp.co.demo.gsi.model.WeatherOperationsSummary;
import jp.co.demo.gsi.service.WeatherCsvRepository;
import jp.co.demo.gsi.service.WeatherDatabaseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * 気象データの運用状況と登録済みファイルの検索画面を提供するMVCコントローラー。
 */
@Controller
public class WeatherOperationsController {

    private static final Logger LOGGER = LoggerFactory.getLogger(WeatherOperationsController.class);
    private static final int PAGE_SIZE = 20;

    private final WeatherCsvRepository csvRepository;

    /**
     * 運用画面が利用する気象データリポジトリを生成する。
     *
     * @param csvRepository 登録済みファイルと集計値を取得するリポジトリ
     */
    public WeatherOperationsController(WeatherCsvRepository csvRepository) {
        this.csvRepository = csvRepository;
    }

    /**
     * DB状態、登録件数、最終登録情報と絞り込み済みの一覧を表示する。
     *
     * @param stationQuery 観測所名またはコードの検索文字列
     * @param periodStart  検索対象期間の開始日
     * @param periodEnd    検索対象期間の終了日
     * @param page         1始まりのページ番号
     * @param model        テンプレートに渡す画面データ
     * @return 運用ダッシュボードまたはエラー表示
     */
    @GetMapping("/weather/operations")
    public Object index(
            @RequestParam(defaultValue = "") String stationQuery,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodStart,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodEnd,
            @RequestParam(defaultValue = "1") long page,
            Model model) {
        if (periodStart != null && periodEnd != null && periodStart.isAfter(periodEnd)) {
            return errorPage(
                    HttpStatus.BAD_REQUEST,
                    "対象期間の開始日は終了日以前にしてください。",
                    "未確認",
                    stationQuery,
                    periodStart,
                    periodEnd);
        }

        try {
            WeatherOperationsSummary summary = csvRepository.findOperationsSummary();
            WeatherDownloadPage downloads = csvRepository.findPage(
                    stationQuery,
                    periodStart,
                    periodEnd,
                    page,
                    PAGE_SIZE);
            model.addAttribute("databaseStatus", "接続正常");
            model.addAttribute("summary", summary);
            model.addAttribute("resultPage", downloads);
            /**
             * 対象要素を追加する。
             */
            addFilters(model, stationQuery, periodStart, periodEnd);
            return "weather-operations";
        } catch (IllegalStateException exception) {
            /**
             * 指定処理を実行する。
             */
            return errorPage(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    exception.getMessage(),
                    "設定未完了",
                    stationQuery,
                    periodStart,
                    periodEnd);
        } catch (WeatherDatabaseException exception) {
            LOGGER.error("Could not load JMA weather operations dashboard", exception);
            return errorPage(
                    HttpStatus.BAD_GATEWAY,
                    exception.getMessage(),
                    "接続エラー",
                    stationQuery,
                    periodStart,
                    periodEnd);
        }
    }

    /**
     * エラー状態を含む運用ダッシュボードを生成する。
     *
     * @param status         HTTPステータス
     * @param message        画面に表示するエラー内容
     * @param databaseStatus 画面に表示するDB状態
     * @param stationQuery   再表示する観測所検索文字列
     * @param periodStart    再表示する検索期間の開始日
     * @param periodEnd      再表示する検索期間の終了日
     * @return エラー情報を設定したダッシュボード
     */
    private ModelAndView errorPage(
            HttpStatus status,
            String message,
            String databaseStatus,
            String stationQuery,
            LocalDate periodStart,
            LocalDate periodEnd) {
        ModelAndView modelAndView = new ModelAndView("weather-operations", status);
        modelAndView.addObject("databaseStatus", databaseStatus);
        modelAndView.addObject("errorMessage", message);
        addFilters(modelAndView, stationQuery, periodStart, periodEnd);
        return modelAndView;
    }

    /**
     * 通常のMVCモデルに検索条件を追加する。
     *
     * @param model        条件を追加するMVCモデル
     * @param stationQuery 観測所検索文字列
     * @param periodStart  検索期間の開始日
     * @param periodEnd    検索期間の終了日
     */
    private void addFilters(
            Model model,
            String stationQuery,
            LocalDate periodStart,
            LocalDate periodEnd) {
        model.addAttribute("stationQuery", stationQuery);
        model.addAttribute("periodStart", periodStart);
        model.addAttribute("periodEnd", periodEnd);
    }

    /**
     * エラー応答のモデルに検索条件を追加する。
     *
     * @param modelAndView 条件を追加するエラー画面
     * @param stationQuery 観測所検索文字列
     * @param periodStart  検索期間の開始日
     * @param periodEnd    検索期間の終了日
     */
    private void addFilters(
            ModelAndView modelAndView,
            String stationQuery,
            LocalDate periodStart,
            LocalDate periodEnd) {
        modelAndView.addObject("stationQuery", stationQuery);
        modelAndView.addObject("periodStart", periodStart);
        modelAndView.addObject("periodEnd", periodEnd);
    }
}

