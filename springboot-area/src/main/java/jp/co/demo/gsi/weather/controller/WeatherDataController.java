package jp.co.demo.gsi.weather.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.validation.Valid;
import jp.co.demo.gsi.weather.model.WeatherDownloadForm;
import jp.co.demo.gsi.weather.model.WeatherElement;
import jp.co.demo.gsi.weather.model.WeatherStation;
import jp.co.demo.gsi.weather.service.JmaObsdlClient;
import jp.co.demo.gsi.weather.service.WeatherCsvRepository;
import jp.co.demo.gsi.weather.service.WeatherDataDownloadService;
import jp.co.demo.gsi.weather.service.WeatherDatabaseException;
import jp.co.demo.gsi.weather.service.WeatherDownload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.ModelAndView;

/**
 * 旧東京専用URLの互換性を保ち、統合気象画面へ誘導するコントローラー。
 */
@Controller
public class WeatherDataController {

    private static final Logger LOGGER = LoggerFactory.getLogger(WeatherDataController.class);
    private static final String TOKYO_REGION_ID = "44";

    private final WeatherDataDownloadService downloadService;
    private final WeatherCsvRepository csvRepository;

    /**
     * 旧東京専用画面が利用する取得処理と気象データリポジトリを設定する。
     *
     * @param downloadService 東京観測所を含む期間・気象項目で気象庁CSVを取得するサービス
     * @param csvRepository 気象データをMySQLへ登録するリポジトリ
     */
    public WeatherDataController(
            WeatherDataDownloadService downloadService,
            WeatherCsvRepository csvRepository) {
        this.downloadService = downloadService;
        this.csvRepository = csvRepository;
    }

    /**
     * 統合前の旧気象データURLを統合された全国観測所画面へ転送する。
     *
     * @return 全国観測所画面へリダイレクトする303相当のレスポンス
     */
    @GetMapping("/weather")
    public String index() {
        return "redirect:/weather/national";
    }

    /**
     * 旧東京専用フォームの入力を検証し、気象庁データを添付ファイルとして取得する。
     *
     * @param form 東京観測所向けの取得期間・気象項目フォーム
     * @param bindingResult フォームバリデーションの結果
     * @return 成功時はCSVまたはZIPの添付ファイル、入力不正時は400、
     *         気象庁通信エラー時は502、処理中断時は503を設定した旧画面
     */
    @PostMapping("/weather/download")
    public Object download(
            @Valid @ModelAttribute("form") WeatherDownloadForm form,
            BindingResult bindingResult) {
        if (bindingResult.hasErrors()) {
            return errorPage(form, HttpStatus.BAD_REQUEST, "入力内容を確認してください。");
        }

        try {
            WeatherDownload download = downloadService.download(form);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.parseMediaType(download.contentType()));
            headers.setContentDisposition(ContentDisposition.attachment()
                    .filename(download.fileName(), StandardCharsets.UTF_8)
                    .build());
            headers.add("X-JMA-Request-Count", Integer.toString(download.requestCount()));
            return new ResponseEntity<>(download.content(), headers, HttpStatus.OK);
        } catch (IllegalArgumentException exception) {
            return errorPage(form, HttpStatus.BAD_REQUEST, exception.getMessage());
        } catch (IOException exception) {
            return errorPage(
                    form,
                    HttpStatus.BAD_GATEWAY,
                    "気象庁からCSVを取得できませんでした。時間をおいて再度お試しください。");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return errorPage(
                    form,
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "データ取得が中断されました。もう一度お試しください。");
        }
    }

    /**
     * 旧東京専用フォームで取得した気象データをMySQLへ登録する。
     *
     * @param form 東京観測所向けの取得期間・気象項目フォーム
     * @param bindingResult フォームバリデーションの結果
     * @param model 登録成功メッセージと画面選択項目を保持するMVCモデル
     * @return 登録成功時は旧画面テンプレート、入力・設定・通信・DBの各エラー時は対応する画面
     */
    @PostMapping("/weather/import")
    public Object importToDatabase(
            @Valid @ModelAttribute("form") WeatherDownloadForm form,
            BindingResult bindingResult,
            Model model) {
        if (bindingResult.hasErrors()) {
            return errorPage(form, HttpStatus.BAD_REQUEST, "入力内容を確認してください。");
        }

        try {
            csvRepository.assertConfigured();
            WeatherDownload download = downloadService.download(form);
            csvRepository.upsert(
                    new WeatherStation(
                            JmaObsdlClient.TOKYO_STATION_NUMBER,
                            "東京",
                            TOKYO_REGION_ID),
                    form.getStartDate(),
                    form.getEndDate(),
                    form.getElementCodes(),
                    download);
            model.addAttribute("form", form);
            model.addAttribute("weatherElements", WeatherElement.values());
            model.addAttribute("earliestDate", WeatherDownloadForm.earliestTokyoData());
            model.addAttribute("latestDate", WeatherDownloadForm.latestAvailableDate());
            model.addAttribute("successMessage", "DBへ登録しました: " + download.fileName());
            return new ModelAndView("weather", model.asMap());
        } catch (IllegalArgumentException exception) {
            return errorPage(form, HttpStatus.BAD_REQUEST, exception.getMessage());
        } catch (IllegalStateException exception) {
            return errorPage(form, HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
        } catch (WeatherDatabaseException exception) {
            LOGGER.error("Could not register Tokyo weather data in MySQL", exception);
            return errorPage(form, HttpStatus.BAD_GATEWAY, exception.getMessage());
        } catch (IOException exception) {
            return errorPage(
                    form,
                    HttpStatus.BAD_GATEWAY,
                    "気象庁からCSVを取得できませんでした。時間をおいて再度お試しください。");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return errorPage(
                    form,
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "データ取得が中断されました。もう一度お試しください。");
        }
    }

    /**
     * 旧東京専用画面へエラー状態と再入力用の選択項目を設定する。
     *
     * @param form 再表示する取得フォーム
     * @param status レスポンスに設定するHTTPステータス
     * @param message 画面へ表示するエラー内容
     * @return エラー情報を設定した旧気象データ画面
     */
    private ModelAndView errorPage(
            WeatherDownloadForm form,
            HttpStatus status,
            String message) {
        ModelAndView modelAndView = new ModelAndView("weather", status);
        modelAndView.addObject("form", form);
        modelAndView.addObject("weatherElements", WeatherElement.values());
        modelAndView.addObject("earliestDate", WeatherDownloadForm.earliestTokyoData());
        modelAndView.addObject("latestDate", WeatherDownloadForm.latestAvailableDate());
        modelAndView.addObject("errorMessage", message);
        return modelAndView;
    }
}

