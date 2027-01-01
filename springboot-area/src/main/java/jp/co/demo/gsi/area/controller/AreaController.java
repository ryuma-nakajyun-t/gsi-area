package jp.co.demo.gsi.area.controller;

import java.util.List;
import java.time.LocalDate;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import jp.co.demo.gsi.area.entity.Area;
import jp.co.demo.gsi.area.service.AreaService;

/**
 * 面積データの一覧、詳細、CSVダウンロードを提供する画面コントローラー。
 */
@Controller
public class AreaController {

    private final AreaService areaService;

    /**
     * 面積データの検索・取得処理を設定する。
     *
     * @param areaService 面積一覧、詳細、調査日の検索サービス
     */
    public AreaController(AreaService areaService) {
        this.areaService = areaService;
    }

    /**
     * 調査日、都道府県、キーワードで絞り込んだ面積一覧画面を表示する。
     *
     * @param surveyDate 表示対象の調査日。未指定の場合は最新調査日を使用する
     * @param prefecture 都道府県名による絞り込み条件
     * @param keyword 自治体名または自治体コードによる絞り込み条件
     * @param model 一覧画面へ渡す面積と検索条件
     * @return 面積一覧テンプレート名
     */
    @GetMapping("/areas")
    public String index(
            @RequestParam(required = false) LocalDate surveyDate,
            @RequestParam(required = false) String prefecture,
            @RequestParam(required = false) String keyword,
            Model model) {
        List<LocalDate> surveyDates = areaService.findSurveyDates();
        if (surveyDate == null && !surveyDates.isEmpty()) {
            surveyDate = surveyDates.get(0);
        }

        List<Area> areas = areaService.findAreas(surveyDate, prefecture, keyword);
        model.addAttribute("areas", areas);
        model.addAttribute("areaCount", areas.size());
        model.addAttribute("surveyDates", surveyDates);
        model.addAttribute("selectedSurveyDate", surveyDate);
        model.addAttribute("prefectures", areaService.findPrefectureNames());
        model.addAttribute("selectedPrefecture", prefecture);
        model.addAttribute("keyword", keyword);
        return "areas";
    }

    /**
     * 指定した自治体と調査日の面積詳細画面を表示する。
     *
     * @param localGovernmentCode 5桁の標準地域コード
     * @param surveyDate 表示対象の調査日。未指定の場合は最新調査日を使用する
     * @param reportRow 面積調PDFの行番号。過去スナップショットの特定時に使用する
     * @param model 詳細画面へ渡す面積データ
     * @return 面積詳細テンプレート名
     * @throws ResponseStatusException コード形式、調査日、または面積データが存在しない場合
     */
    @GetMapping("/areas/{localGovernmentCode}")
    public String detail(
            @PathVariable String localGovernmentCode,
            @RequestParam(required = false) LocalDate surveyDate,
            @RequestParam(required = false) Integer reportRow,
            Model model) {
        if (!localGovernmentCode.matches("[0-9]{5}")) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }

        if (surveyDate == null) {
            List<LocalDate> surveyDates = areaService.findSurveyDates();
            if (surveyDates.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            }
            surveyDate = surveyDates.get(0);
        }

        Optional<Area> area = areaService.findArea(localGovernmentCode, surveyDate, reportRow);
        model.addAttribute("area", area.orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        return "area-detail";
    }

    /**
     * 絞り込み条件に一致する面積一覧をUTF-8 BOM付きCSVとして出力する。
     *
     * @param surveyDate 出力対象の調査日。未指定の場合は最新調査日を使用する
     * @param prefecture 都道府県名による絞り込み条件
     * @param keyword 自治体名または自治体コードによる絞り込み条件
     * @return CSV本文とダウンロードファイル名を含むレスポンス
     */
    @GetMapping("/areas.csv")
    public ResponseEntity<byte[]> downloadCsv(
            @RequestParam(required = false) LocalDate surveyDate,
            @RequestParam(required = false) String prefecture,
            @RequestParam(required = false) String keyword) {
        if (surveyDate == null) {
            List<LocalDate> dates = areaService.findSurveyDates();
            surveyDate = dates.isEmpty() ? null : dates.get(0);
        }

        List<Area> areas = areaService.findAreas(surveyDate, prefecture, keyword);
        StringBuilder csv = new StringBuilder(
                "都道府県,区分,名称,標準地域コード,面積(km2),備考,調査日,出典名,出典URL\n");
        for (Area area : areas) {
            csv.append(csvValue(area.prefectureName())).append(',');
            csv.append(area.unitType().equals("PREFECTURE") ? "都道府県" : "市区町村").append(',');
            csv.append(csvValue(area.unitName())).append(',');
            csv.append(csvValue(area.localGovernmentCode())).append(',');
            csv.append(area.areaKm2() == null ? "" : area.areaKm2().toPlainString()).append(',');
            csv.append(csvValue(area.areaNote())).append(',');
            csv.append(area.surveyDate()).append(',');
            csv.append(csvValue(area.sourceName())).append(',');
            csv.append(csvValue(area.sourceUrl())).append('\n');
        }

        byte[] bom = new byte[] { (byte) 0xef, (byte) 0xbb, (byte) 0xbf };
        byte[] body = csv.toString().getBytes(StandardCharsets.UTF_8);
        byte[] result = new byte[bom.length + body.length];
        System.arraycopy(bom, 0, result, 0, bom.length);
        System.arraycopy(body, 0, result, bom.length, body.length);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"area-list.csv\"")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(result);
    }

    /**
     * CSVセルの特殊文字をエスケープする。
     *
     * @param value エスケープ対象の文字列
     * @return ダブルクォートで囲んだ値、または元の文字列
     */
    private String csvValue(String value) {
        if (value == null) {
            return "";
        }
        String escaped = value.replace("\"", "\"\"");
        if (escaped.contains(",") || escaped.contains("\"") || escaped.contains("\n")) {
            return "\"" + escaped + "\"";
        }
        return escaped;
    }
}

