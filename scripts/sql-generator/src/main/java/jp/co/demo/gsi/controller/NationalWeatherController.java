package jp.co.demo.gsi.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import jp.co.demo.gsi.model.WeatherDownloadForm;
import jp.co.demo.gsi.model.WeatherElement;
import jp.co.demo.gsi.service.NationalWeatherService;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.ModelAndView;

import jakarta.validation.Valid;

@Controller
public class NationalWeatherController {

    private static final Logger LOGGER = LoggerFactory.getLogger(NationalWeatherController.class);

    private final NationalWeatherService nationalWeatherService;

    /**
     * インスタンスを初期化する。
     */
    public NationalWeatherController(NationalWeatherService nationalWeatherService) {
        this.nationalWeatherService = nationalWeatherService;
    }

    @GetMapping("/weather/national")
    /**
     * 指定処理を実行する。
     */
    public String index(@ModelAttribute("form") WeatherDownloadForm form, Model model) {
        form.setStartDate(LocalDate.of(2025, 1, 1));
        form.setEndDate(WeatherDownloadForm.latestAvailableDate());
        /**
         * 指定処理を実行する。
         */
        populatePageModel(model.asMap(), "", "", null, null);
        return "national-weather";
    }

    @GetMapping("/weather/national/regions/{regionId}/stations")
    @ResponseBody
    /**
     * 指定処理を実行する。
     */
    public ResponseEntity<?> stations(@PathVariable String regionId) {
        try {
            return ResponseEntity.ok(nationalWeatherService.findStations(regionId));
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().build();
        } catch (IOException exception) {
            LOGGER.warn("Could not retrieve JMA stations for region {}", regionId, exception);
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
    }

    @PostMapping("/weather/national/download")
    /**
     * 対象データをダウンロードする。
     */
    public Object download(
            @Valid @ModelAttribute("form") WeatherDownloadForm form,
            BindingResult bindingResult,
            @RequestParam(required = false) String regionId,
            @RequestParam(required = false) String stationId) {
        if (bindingResult.hasErrors()) {
            /**
             * 指定処理を実行する。
             */
            return errorPage(form, regionId, stationId, HttpStatus.BAD_REQUEST,
                    "入力内容を確認してください。");
        }
        try {
            /**
             * 対象データをダウンロードする。
             */
            return downloadResponse(nationalWeatherService.download(form, regionId, stationId));
        } catch (IllegalArgumentException exception) {
            /**
             * 指定処理を実行する。
             */
            return errorPage(form, regionId, stationId, HttpStatus.BAD_REQUEST, exception.getMessage());
        } catch (IOException exception) {
            LOGGER.warn("Could not download JMA weather data", exception);
            /**
             * 指定処理を実行する。
             */
            return errorPage(form, regionId, stationId, HttpStatus.BAD_GATEWAY,
                    "気象庁からCSVを取得できませんでした。時間をおいて再度お試しください。");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return errorPage(form, regionId, stationId, HttpStatus.SERVICE_UNAVAILABLE,
                    "データ取得が中断されました。もう一度お試しください。");
        }
    }

    @PostMapping("/weather/national/import")
    /**
     * Imports the target data.
     */
    public Object importToDatabase(
            @Valid @ModelAttribute("form") WeatherDownloadForm form,
            BindingResult bindingResult,
            @RequestParam(required = false) String regionId,
            @RequestParam(required = false) String stationId,
            Model model) {
        if (bindingResult.hasErrors()) {
            /**
             * 指定処理を実行する。
             */
            return errorPage(form, regionId, stationId, HttpStatus.BAD_REQUEST,
                    "入力内容を確認してください。");
        }
        try {
            WeatherDownload download = nationalWeatherService.importToDatabase(form, regionId, stationId);
            /**
             * 指定処理を実行する。
             */
            populatePageModel(
                    model.asMap(),
                    regionId,
                    stationId,
                    "DBへ登録しました: " + download.fileName(),
                    null);
            return new ModelAndView("national-weather", model.asMap());
        } catch (IllegalArgumentException exception) {
            /**
             * 指定処理を実行する。
             */
            return errorPage(form, regionId, stationId, HttpStatus.BAD_REQUEST, exception.getMessage());
        } catch (IllegalStateException exception) {
            /**
             * 指定処理を実行する。
             */
            return errorPage(form, regionId, stationId, HttpStatus.SERVICE_UNAVAILABLE,
                    exception.getMessage());
        } catch (WeatherDatabaseException exception) {
            LOGGER.error("Could not register JMA weather data in MySQL", exception);
            /**
             * 指定処理を実行する。
             */
            return errorPage(form, regionId, stationId, HttpStatus.BAD_GATEWAY, exception.getMessage());
        } catch (IOException exception) {
            LOGGER.warn("Could not download JMA weather data for database import", exception);
            /**
             * 指定処理を実行する。
             */
            return errorPage(form, regionId, stationId, HttpStatus.BAD_GATEWAY,
                    "気象庁からCSVを取得できませんでした。時間をおいて再度お試しください。");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            /**
             * 指定処理を実行する。
             */
            return errorPage(form, regionId, stationId, HttpStatus.SERVICE_UNAVAILABLE,
                    "データ取得が中断されました。もう一度お試しください。");
        }
    }

    /**
     * 対象データをダウンロードする。
     */
    private ResponseEntity<byte[]> downloadResponse(WeatherDownload download) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(download.contentType()));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(download.fileName(), StandardCharsets.UTF_8)
                .build());
        headers.add("X-JMA-Request-Count", Integer.toString(download.requestCount()));
        return new ResponseEntity<>(download.content(), headers, HttpStatus.OK);
    }

    /**
     * 指定処理を実行する。
     */
    private ModelAndView errorPage(
            WeatherDownloadForm form,
            String regionId,
            String stationId,
            HttpStatus status,
            String message) {
        ModelAndView modelAndView = new ModelAndView("national-weather", status);
        populatePageModel(
                modelAndView.getModelMap(),
                regionId,
                stationId,
                null,
                message);
        modelAndView.addObject("form", form);
        return modelAndView;
    }

    /**
     * 指定処理を実行する。
     */
    private void populatePageModel(
            Map<String, Object> model,
            String regionId,
            String stationId,
            String successMessage,
            String errorMessage) {
        model.put("weatherElements", WeatherElement.values());
        model.put("earliestDate", WeatherDownloadForm.earliestTokyoData());
        model.put("latestDate", WeatherDownloadForm.latestAvailableDate());
        model.put("selectedRegionId", regionId == null ? "" : regionId);
        model.put("selectedStationId", stationId == null ? "" : stationId);
        try {
            model.put("regions", nationalWeatherService.findRegions());
        } catch (IOException exception) {
            LOGGER.warn("Could not retrieve JMA region list", exception);
            if (errorMessage == null) {
                errorMessage = "気象庁から地域一覧を取得できませんでした。時間をおいて再読み込みしてください。";
            }
            model.put("regions", List.of());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            if (errorMessage == null) {
                errorMessage = "地域一覧の取得が中断されました。再読み込みしてください。";
            }
            model.put("regions", List.of());
        }
        model.put("successMessage", successMessage);
        model.put("errorMessage", errorMessage);
    }
}

