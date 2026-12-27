package jp.co.demo.area.controller;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;

import jp.co.demo.area.entity.IsjAddress;
import jp.co.demo.area.entity.IsjDownload;
import jp.co.demo.area.service.IsjDownloadJobManager;
import jp.co.demo.area.service.IsjOfficialDownloadCatalog;
import jp.co.demo.area.service.IsjOfficialDownloadCatalog.GeneratedZip;
import jp.co.demo.area.service.IsjService;

/**
 * 位置参照データの検索、ダウンロード登録、ZIP取込を提供する画面コントローラー。
 */
@Controller
public class IsjController {

    private final IsjService isjService;
    private final IsjOfficialDownloadCatalog downloadCatalog;
    private final IsjDownloadJobManager downloadJobManager;

    public IsjController(
            IsjService isjService,
            IsjOfficialDownloadCatalog downloadCatalog,
            IsjDownloadJobManager downloadJobManager) {
        this.isjService = isjService;
        this.downloadCatalog = downloadCatalog;
        this.downloadJobManager = downloadJobManager;
    }

    @GetMapping("/isj")
    public String index(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String prefecture,
            @RequestParam(required = false) String municipalityCode,
            Model model) {
        List<IsjAddress> addresses = isjService.findAddresses(keyword, prefecture, municipalityCode);
        model.addAttribute("addresses", addresses);
        model.addAttribute("downloads", isjService.findDownloads());
        model.addAttribute("keyword", keyword);
        model.addAttribute("prefecture", prefecture);
        model.addAttribute("municipalityCode", municipalityCode);
        model.addAttribute("prefectures", isjService.findPrefectureNames());
        model.addAttribute("municipalities", isjService.findMunicipalities());
        model.addAttribute("surveyYears", isjService.findSurveyYears());
        return "isj";
    }

    @PostMapping("/isj/download")
    public String download(
            @RequestParam String sourceUrl,
            @RequestParam String surveyYear,
            @RequestParam String level,
            @RequestParam(required = false) String prefectureCode,
            @RequestParam(required = false, defaultValue = "") String destinationSubdirectory) {
        downloadJobManager.start(List.of(sourceUrl), surveyYear, level,
                prefectureCode, destinationSubdirectory);
        return "redirect:/isj";
    }

    /**
     * 公式サイトの選択条件に対応するZIP直リンクを返す。
     *
     * @param surveyYear 整備年度
     * @param level データレベル
     * @param prefectureCode 都道府県コード。空欄の場合は全国
     * @return ファイル名とZIP直リンクの一覧
     */
    @GetMapping("/isj/download-urls")
    @ResponseBody
    public ResponseEntity<?> generateDownloadUrls(
            @RequestParam String surveyYear,
            @RequestParam String level,
            @RequestParam(required = false) String prefectureCode) {
        try {
            List<GeneratedZip> urls = downloadCatalog.generateUrls(
                    surveyYear, level, prefectureCode);
            return ResponseEntity.ok(urls);
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(new ApiError(exception.getMessage()));
        } catch (java.io.IOException exception) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(new ApiError(exception.getMessage()));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new ApiError("公式サイトとの通信が中断されました。"));
        }
    }

    /**
     * 複数ZIPの非同期ダウンロードを開始する。
     *
     * @param request URL、年度、レベル、保存先を含むリクエスト
     * @return 進捗照会に使うジョブID
     */
    @PostMapping("/isj/download-jobs")
    @ResponseBody
    public ResponseEntity<?> startDownloadJob(@RequestBody DownloadRequest request) {
        try {
            String id = downloadJobManager.start(
                    request.sourceUrls(),
                    request.surveyYear(),
                    request.level(),
                    request.prefectureCode(),
                    request.destinationSubdirectory());
            return ResponseEntity.accepted().body(new DownloadJobStarted(id));
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(new ApiError(exception.getMessage()));
        }
    }

    /**
     * 非同期ダウンロードの進捗を返す。
     *
     * @param id ダウンロードジョブID
     * @return 進捗情報。存在しない場合は404
     */
    @GetMapping("/isj/download-jobs/{id}")
    @ResponseBody
    public ResponseEntity<?> getDownloadJobStatus(@PathVariable String id) {
        Optional<IsjDownloadJobManager.JobStatus> status = downloadJobManager.status(id);
        return status.<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/isj/upload")
    public String upload(
            @RequestParam MultipartFile archive,
            @RequestParam String surveyYear,
            @RequestParam String level,
            @RequestParam(required = false) String prefectureCode) {
        isjService.uploadAndImport(archive, surveyYear, level, prefectureCode);
        return "redirect:/isj";
    }

    @GetMapping("/isj.sql")
    public ResponseEntity<byte[]> exportSql() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"isj-address-insert.sql\"")
                .contentType(MediaType.parseMediaType("application/sql;charset=UTF-8"))
                .body(isjService.exportSql());
    }

    /**
     * 複数ファイルのダウンロード開始リクエスト。
     */
    public record DownloadRequest(
            List<String> sourceUrls,
            String surveyYear,
            String level,
            String prefectureCode,
            String destinationSubdirectory) {
    }

    /**
     * 非同期ジョブ開始時に返すID。
     */
    public record DownloadJobStarted(String id) {
    }

    /**
     * APIで画面に返すエラー内容。
     */
    public record ApiError(String message) {
    }
}
