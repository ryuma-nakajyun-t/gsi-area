package jp.co.demo.gsi.weather.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import jp.co.demo.gsi.weather.model.WeatherDownloadForm;
import jp.co.demo.gsi.weather.model.WeatherElement;
import jp.co.demo.gsi.weather.service.NationalWeatherService;
import jp.co.demo.gsi.weather.service.WeatherDatabaseException;
import jp.co.demo.gsi.weather.service.WeatherDownload;
import jp.co.demo.gsi.operations.service.OperationLogRecorder;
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
import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.Valid;

/**
 * 全国観測所の気象CSVダウンロードを提供するコントローラー。
 */
@Controller
public class NationalWeatherController {

    private static final Logger LOGGER = LoggerFactory.getLogger(NationalWeatherController.class);

    private final NationalWeatherService nationalWeatherService;
    private final OperationLogRecorder operationLogRecorder;

    /**
     * 全国観測所の取得処理と操作履歴記録に必要な依存を設定する。
     *
     * @param nationalWeatherService 観測地域・観測所の取得、気象データのダウンロード、
     *                               アップロード済みファイルのMySQL登録を統合するサービス
     * @param operationLogRecorder 気象データ取得処理の成功・失敗を操作履歴へ記録するクラス
     */
    public NationalWeatherController(
            NationalWeatherService nationalWeatherService,
            OperationLogRecorder operationLogRecorder) {
        this.nationalWeatherService = nationalWeatherService;
        this.operationLogRecorder = operationLogRecorder;
    }

    /**
     * 全国観測所の気象データ取得画面を表示し、既定選択値を画面モデルへ設定する。
     * 初回表示時は関東地方（地域コード44）の東京観測所を既定選択する。
     *
     * @param form 気象データ取得の開始日、終了日、気象項目を保持するフォーム
     * @param regionId 初期選択または再表示する地域コード。未指定時は東京地域を使用する
     * @param stationId 初期選択または再表示する観測所コード。未指定時は東京観測所を使用する
     * @param model 気象項目、取得可能期間、地域・観測所一覧を格納する画面モデル
     * @return 全国観測所の気象データ取得テンプレート名
     */
    @GetMapping("/weather/national")
    public String index(
            @ModelAttribute("form") WeatherDownloadForm form,
            @RequestParam(required = false) String regionId,
            @RequestParam(required = false) String stationId,
            Model model) {
        form.setStartDate(LocalDate.of(2025, 1, 1));
        form.setEndDate(WeatherDownloadForm.latestAvailableDate());
        WeatherDownloadForm uploadForm = new WeatherDownloadForm();
        model.addAttribute("uploadForm", uploadForm);
        if (regionId == null && stationId == null) {
            regionId = "44";
            stationId = "s47662";
        }
        populatePageModel(model.asMap(), regionId, stationId, null, null);
        populateUploadPageModel(
                model.asMap(), regionId, stationId, null, null, uploadForm);
        return "national-weather";
    }

    /**
     * 指定地域に属する現在利用可能な観測所一覧をJSONとして取得する。
     *
     * @param regionId 2桁の地域コード
     * @return 有効な観測所一覧を持つ200応答、地域コード不正時は400、
     *         気象庁通信エラー時は502、中断時は503
     */
    @GetMapping("/weather/national/regions/{regionId}/stations")
    @ResponseBody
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

    /**
     * 入力フォームの期間・気象項目で気象庁からCSVまたはZIPを取得し添付ファイルとして返す。
     * 処理の成否は操作履歴にも記録する。
     *
     * @param form バリデーション済みの取得期間と気象項目
     * @param bindingResult フォームバリデーションの結果
     * @param regionId 選択した地域コード
     * @param stationId 選択した観測所コード
     * @return 成功時は取得ファイル、入力不正時は400、気象庁通信エラー時は502、
     *         処理中断時は503を設定した全国観測所画面または添付ファイル応答
     */
    @PostMapping("/weather/national/download")
    public Object download(
            @Valid @ModelAttribute("form") WeatherDownloadForm form,
            BindingResult bindingResult,
            @RequestParam(required = false) String regionId,
            @RequestParam(required = false) String stationId) {
        if (bindingResult.hasErrors()) {
            return errorPage(form, regionId, stationId, HttpStatus.BAD_REQUEST,
                    "入力内容を確認してください。");
        }
        try {
            WeatherDownload download =
                    nationalWeatherService.download(form, regionId, stationId);
            operationLogRecorder.record(
                    "weather",
                    "気象データ",
                    "気象庁CSV取得",
                    "success",
                    "完了",
                    stationId + " / " + form.getStartDate() + " ～ " + form.getEndDate()
                            + " / " + String.join(",", form.getElementCodes()),
                    download.fileName(),
                    "");
            return downloadResponse(download);
        } catch (IllegalArgumentException exception) {
            operationLogRecorder.record(
                    "weather", "気象データ", "気象庁CSV取得",
                    "failure", "失敗", "入力内容に問題があります。",
                    "", exception.getMessage());
            return errorPage(form, regionId, stationId, HttpStatus.BAD_REQUEST, exception.getMessage());
        } catch (IOException exception) {
            LOGGER.warn("Could not download JMA weather data", exception);
            operationLogRecorder.record(
                    "weather", "気象データ", "気象庁CSV取得",
                    "failure", "失敗", "気象庁からCSVを取得できませんでした。",
                    "", exception.getMessage());
            return errorPage(form, regionId, stationId, HttpStatus.BAD_GATEWAY,
                    "気象庁からCSVを取得できませんでした。時間をおいて再度お試しください。");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            operationLogRecorder.record(
                    "weather", "気象データ", "気象庁CSV取得",
                    "failure", "失敗", "データ取得が中断されました。",
                    "", "処理が中断されました");
            return errorPage(form, regionId, stationId, HttpStatus.SERVICE_UNAVAILABLE,
                    "データ取得が中断されました。もう一度お試しください。");
        }
    }

    /**
     * アップロードされたCSVまたはZIPを選択中の観測所・期間・気象項目に紐づけてMySQLへ登録する。
     *
     * @param file 登録対象のCSVまたはZIP。最大200MB
     * @param uploadForm 登録期間と気象項目を保持するアップロード用フォーム
     * @param bindingResult アップロードフォームのバリデーション結果
     * @param uploadRegionId アップロード先の地域コード
     * @param uploadStationId アップロード先の観測所コード
     * @param model 登録後の画面データを保持するMVCモデル
     * @return 登録成功時は登録完了メッセージ付き画面、入力不正時は400、
     *         DB未設定時は503、DBまたはファイル読み込みエラー時は502または400、
     *         処理中断時は503を設定した画面
     */
    @PostMapping("/weather/national/import-file")
    public Object importFile(
            @RequestParam("file") MultipartFile file,
            @Valid @ModelAttribute("uploadForm") WeatherDownloadForm uploadForm,
            BindingResult bindingResult,
            @RequestParam(required = false) String uploadRegionId,
            @RequestParam(required = false) String uploadStationId,
            Model model) {
        if (bindingResult.hasErrors()) {
            return uploadErrorPage(
                    uploadForm,
                    uploadRegionId,
                    uploadStationId,
                    HttpStatus.BAD_REQUEST,
                    "入力内容を確認してください。");
        }
        try {
            WeatherDownload download = nationalWeatherService.importFile(
                    file,
                    uploadForm,
                    uploadRegionId,
                    uploadStationId);
            populateUploadPageModel(
                    model.asMap(),
                    uploadRegionId,
                    uploadStationId,
                    "アップロードしたファイルをDBへ登録しました: " + download.fileName(),
                    null,
                    uploadForm);
            if (!model.containsAttribute("form")) {
                model.addAttribute("form", new WeatherDownloadForm());
            }
            return new ModelAndView("national-weather", model.asMap());
        } catch (IllegalArgumentException exception) {
            return uploadErrorPage(
                    uploadForm,
                    uploadRegionId,
                    uploadStationId,
                    HttpStatus.BAD_REQUEST,
                    exception.getMessage());
        } catch (IllegalStateException exception) {
            return uploadErrorPage(
                    uploadForm,
                    uploadRegionId,
                    uploadStationId,
                    HttpStatus.SERVICE_UNAVAILABLE,
                    exception.getMessage());
        } catch (WeatherDatabaseException exception) {
            LOGGER.error("Could not register uploaded JMA weather data in MySQL", exception);
            return uploadErrorPage(
                    uploadForm,
                    uploadRegionId,
                    uploadStationId,
                    HttpStatus.BAD_GATEWAY,
                    exception.getMessage());
        } catch (IOException exception) {
            LOGGER.warn("Could not read uploaded JMA weather data", exception);
            return uploadErrorPage(
                    uploadForm,
                    uploadRegionId,
                    uploadStationId,
                    HttpStatus.BAD_REQUEST,
                    "アップロードファイルを読み込めませんでした。");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return uploadErrorPage(
                    uploadForm,
                    uploadRegionId,
                    uploadStationId,
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "観測所一覧の取得が中断されました。再度お試しください。");
        }
    }

    /**
     * 気象データ取得結果をブラウザーの添付ファイル応答へ変換する。
     * レスポンスヘッダーにはファイル名、MIMEタイプ、分割取得リクエスト件数を設定する。
     *
     * @param download 気象庁またはローカルファイルから得られたダウンロード情報
     * @return HTTP 200と添付ファイルヘッダーを持つバイナリレスポンス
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
     * 気象データ取得エラー時に、取得画面とアップロード画面の両方の表示情報を構築する。
     *
     * @param form 再表示する取得フォーム
     * @param regionId 再選択する地域コード
     * @param stationId 再選択する観測所コード
     * @param status レスポンスに設定するHTTPステータス
     * @param message 取得画面へ表示するエラー内容
     * @return エラー状態と入力内容を設定した全国観測所画面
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
        WeatherDownloadForm uploadForm = new WeatherDownloadForm();
        populateUploadPageModel(
                modelAndView.getModelMap(),
                regionId,
                stationId,
                null,
                null,
                uploadForm);
        modelAndView.addObject("form", form);
        modelAndView.addObject("uploadForm", uploadForm);
        return modelAndView;
    }

    /**
     * アップロードエラー時に、アップロード画面と通常の取得画面の表示情報を構築する。
     *
     * @param uploadForm 再表示するアップロードフォーム
     * @param uploadRegionId 再選択するアップロード地域コード
     * @param uploadStationId 再選択するアップロード観測所コード
     * @param status レスポンスに設定するHTTPステータス
     * @param message アップロード画面へ表示するエラー内容
     * @return エラー状態と入力内容を設定した全国観測所画面
     */
    private ModelAndView uploadErrorPage(
            WeatherDownloadForm uploadForm,
            String uploadRegionId,
            String uploadStationId,
            HttpStatus status,
            String message) {
        ModelAndView modelAndView = new ModelAndView("national-weather", status);
        populateUploadPageModel(
                modelAndView.getModelMap(),
                uploadRegionId,
                uploadStationId,
                null,
                message,
                uploadForm);
        WeatherDownloadForm form = new WeatherDownloadForm();
        populatePageModel(
                modelAndView.getModelMap(),
                uploadRegionId,
                uploadStationId,
                null,
                null);
        modelAndView.addObject("form", form);
        modelAndView.addObject("uploadForm", uploadForm);
        return modelAndView;
    }

    /**
     * アップロードパネルの選択値、項目一覧、期間、成功・エラー表示を画面モデルへ設定する。
     *
     * @param model アップロードパネルを設定する画面モデル
     * @param regionId 選択中の地域コード
     * @param stationId 選択中の観測所コード
     * @param successMessage 表示する成功メッセージ。未表示時は{@code null}
     * @param errorMessage 表示するエラーメッセージ。未表示時は{@code null}
     * @param uploadForm 再表示するアップロードフォーム
     */
    private void populateUploadPageModel(
            Map<String, Object> model,
            String regionId,
            String stationId,
            String successMessage,
            String errorMessage,
            WeatherDownloadForm uploadForm) {
        model.put("uploadForm", uploadForm);
        model.put("uploadWeatherElements", WeatherElement.values());
        model.put("uploadEarliestDate", WeatherDownloadForm.earliestTokyoData());
        model.put("uploadLatestDate", WeatherDownloadForm.latestAvailableDate());
        model.put("uploadSelectedRegionId", regionId == null ? "" : regionId);
        model.put("uploadSelectedStationId", stationId == null ? "" : stationId);
        model.put("uploadSuccessMessage", successMessage);
        model.put("uploadErrorMessage", errorMessage);
    }

    /**
     * 気象データ取得パネルに地域一覧、項目一覧、期間、選択値、メッセージを設定する。
     * 気象庁への地域一覧取得に失敗した場合は地域一覧を空にし、画面へ警告を設定する。
     *
     * @param model 取得パネルを設定する画面モデル
     * @param regionId 選択中の地域コード
     * @param stationId 選択中の観測所コード
     * @param successMessage 表示する成功メッセージ。未表示時は{@code null}
     * @param errorMessage 表示するエラーメッセージ。未表示時は{@code null}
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

