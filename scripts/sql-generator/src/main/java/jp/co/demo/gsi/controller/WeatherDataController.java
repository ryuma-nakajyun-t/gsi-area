package jp.co.demo.gsi.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.validation.Valid;
import jp.co.demo.gsi.model.WeatherDownloadForm;
import jp.co.demo.gsi.model.WeatherElement;
import jp.co.demo.gsi.model.WeatherStation;
import jp.co.demo.gsi.service.JmaObsdlClient;
import jp.co.demo.gsi.service.WeatherCsvRepository;
import jp.co.demo.gsi.service.WeatherDataDownloadService;
import jp.co.demo.gsi.service.WeatherDatabaseException;
import jp.co.demo.gsi.service.WeatherDownload;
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

@Controller
public class WeatherDataController {

    private static final Logger LOGGER = LoggerFactory.getLogger(WeatherDataController.class);
    private static final String TOKYO_REGION_ID = "44";

    private final WeatherDataDownloadService downloadService;
    private final WeatherCsvRepository csvRepository;

    /**
     * インスタンスを初期化する。
     */
    public WeatherDataController(
            WeatherDataDownloadService downloadService,
            WeatherCsvRepository csvRepository) {
        this.downloadService = downloadService;
        this.csvRepository = csvRepository;
    }

    @GetMapping("/weather")
    /**
     * 指定処理を実行する。
     */
    public String index(@ModelAttribute("form") WeatherDownloadForm form, Model model) {
        model.addAttribute("weatherElements", WeatherElement.values());
        model.addAttribute("earliestDate", WeatherDownloadForm.earliestTokyoData());
        model.addAttribute("latestDate", WeatherDownloadForm.latestAvailableDate());
        return "weather";
    }

    @PostMapping("/weather/download")
    /**
     * 対象データをダウンロードする。
     */
    public Object download(
            @Valid @ModelAttribute("form") WeatherDownloadForm form,
            BindingResult bindingResult) {
        if (bindingResult.hasErrors()) {
            /**
             * 指定処理を実行する。
             */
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
            /**
             * 指定処理を実行する。
             */
            return errorPage(form, HttpStatus.BAD_REQUEST, exception.getMessage());
        } catch (IOException exception) {
            /**
             * 指定処理を実行する。
             */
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

    @PostMapping("/weather/import")
    /**
     * Imports the target data.
     */
    public Object importToDatabase(
            @Valid @ModelAttribute("form") WeatherDownloadForm form,
            BindingResult bindingResult,
            Model model) {
        if (bindingResult.hasErrors()) {
            /**
             * 指定処理を実行する。
             */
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
            /**
             * 指定処理を実行する。
             */
            return errorPage(form, HttpStatus.BAD_REQUEST, exception.getMessage());
        } catch (IllegalStateException exception) {
            /**
             * 指定処理を実行する。
             */
            return errorPage(form, HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
        } catch (WeatherDatabaseException exception) {
            LOGGER.error("Could not register Tokyo weather data in MySQL", exception);
            /**
             * 指定処理を実行する。
             */
            return errorPage(form, HttpStatus.BAD_GATEWAY, exception.getMessage());
        } catch (IOException exception) {
            /**
             * 指定処理を実行する。
             */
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
     * 指定処理を実行する。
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

