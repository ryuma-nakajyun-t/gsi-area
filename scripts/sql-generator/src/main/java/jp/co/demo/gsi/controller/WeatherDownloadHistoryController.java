package jp.co.demo.gsi.controller;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import jp.co.demo.gsi.model.WeatherDownloadRecord;
import jp.co.demo.gsi.service.WeatherCsvRepository;
import jp.co.demo.gsi.service.WeatherDatabaseException;
import jp.co.demo.gsi.service.WeatherDownload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * DB登録済み気象データの一覧、詳細、ファイル再取得を提供するMVCコントローラー。
 */
@Controller
public class WeatherDownloadHistoryController {

    private static final Logger LOGGER = LoggerFactory.getLogger(WeatherDownloadHistoryController.class);

    private final WeatherCsvRepository csvRepository;

    /**
     * 登録済みデータの読み込みに利用するリポジトリを設定する。
     *
     * @param csvRepository 気象データを読み書きするリポジトリ
     */
    public WeatherDownloadHistoryController(WeatherCsvRepository csvRepository) {
        this.csvRepository = csvRepository;
    }

    /**
     * DBに登録されたファイルの一覧を新しい登録順で表示する。
     *
     * @param model テンプレートに渡す一覧データ
     * @return 登録済みデータ一覧またはエラー表示
     */
    @GetMapping("/weather/downloads")
    public Object list(Model model) {
        try {
            model.addAttribute("downloads", csvRepository.findAll());
            return "weather-downloads";
        } catch (IllegalStateException exception) {
            /**
             * Retrieves the target list.
             */
            return listError(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
        } catch (WeatherDatabaseException exception) {
            LOGGER.error("Could not load saved JMA weather downloads", exception);
            return listError(HttpStatus.BAD_GATEWAY, exception.getMessage());
        }
    }

    /**
     * 観測所、期間、気象項目をキーに登録内容の詳細を表示する。
     *
     * @param stationCode  気象庁の観測所コード
     * @param startDate    取得期間の開始日
     * @param endDate      取得期間の終了日
     * @param elementCodes 取得した気象項目コード（カンマ区切り）
     * @param model        テンプレートに渡す詳細データ
     * @return 詳細画面。対象が存在しない場合は404の詳細画面
     */
    @GetMapping("/weather/downloads/detail")
    public Object detail(
            @RequestParam String stationCode,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam String elementCodes,
            Model model) {
        try {
            Optional<WeatherDownloadRecord> record = csvRepository.findByKey(stationCode, startDate, endDate,
                    elementCodes);
            if (record.isEmpty()) {
                /**
                 * 指定処理を実行する。
                 */
                return detailError(HttpStatus.NOT_FOUND, "指定された登録データが見つかりません。");
            }
            model.addAttribute("download", record.get());
            return "weather-download-detail";
        } catch (IllegalStateException exception) {
            /**
             * 指定処理を実行する。
             */
            return detailError(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
        } catch (WeatherDatabaseException exception) {
            LOGGER.error("Could not load JMA weather download details", exception);
            return detailError(HttpStatus.BAD_GATEWAY, exception.getMessage());
        }
    }

    /**
     * DBに保存されたCSVまたはZIPを添付ファイルとして返す。
     *
     * @param stationCode  気象庁の観測所コード
     * @param startDate    取得期間の開始日
     * @param endDate      取得期間の終了日
     * @param elementCodes 取得した気象項目コード（カンマ区切り）
     * @return 保存ファイルのHTTP応答。対象が存在しない場合は404
     */
    @GetMapping("/weather/downloads/file")
    public ResponseEntity<byte[]> file(
            @RequestParam String stationCode,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam String elementCodes) {
        try {
            Optional<WeatherDownload> download = csvRepository.findFile(stationCode, startDate, endDate, elementCodes);
            if (download.isEmpty()) {
                return ResponseEntity.notFound().build();
            }
            /**
             * 指定処理を実行する。
             */
            return fileResponse(download.get());
        } catch (IllegalStateException exception) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        } catch (WeatherDatabaseException exception) {
            LOGGER.error("Could not load saved JMA weather file", exception);
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
        }
    }

    /**
     * エラー状態を含む登録済みデータ一覧を生成する。
     *
     * @param status  HTTPステータス
     * @param message 画面に表示するエラー内容
     * @return 一覧データを空にしてエラーを設定した画面
     */
    private ModelAndView listError(HttpStatus status, String message) {
        ModelAndView modelAndView = new ModelAndView("weather-downloads", status);
        modelAndView.addObject("downloads", List.of());
        modelAndView.addObject("errorMessage", message);
        return modelAndView;
    }

    /**
     * エラー状態を含む登録データ詳細画面を生成する。
     *
     * @param status  HTTPステータス
     * @param message 画面に表示するエラー内容
     * @return エラーを設定した詳細画面
     */
    private ModelAndView detailError(HttpStatus status, String message) {
        ModelAndView modelAndView = new ModelAndView("weather-download-detail", status);
        modelAndView.addObject("errorMessage", message);
        return modelAndView;
    }

    /**
     * 保存ファイルを添付ファイルとして返すHTTP応答を組み立てる。
     *
     * @param download DBから取得した保存ファイル
     * @return ファイル名とMIMEタイプを設定したHTTP応答
     */
    private ResponseEntity<byte[]> fileResponse(WeatherDownload download) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(download.contentType()));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(download.fileName(), StandardCharsets.UTF_8)
                .build());
        return new ResponseEntity<>(download.content(), headers, HttpStatus.OK);
    }
}

