package jp.co.demo.gsi.area.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.ModelAndView;

import jakarta.validation.Valid;
import jp.co.demo.gsi.area.model.SqlGenerationForm;
import jp.co.demo.gsi.area.service.AreaSqlGenerationService;
import jp.co.demo.gsi.area.model.GeneratedSql;
import jp.co.demo.gsi.operations.service.OperationLogRecorder;

/**
 * 面積データからSQLを生成する画面と実行APIを提供するコントローラー。
 */
@Controller
public class AreaSqlGeneratorController {

    private final AreaSqlGenerationService generationService;
    private final OperationLogRecorder operationLogRecorder;

    /**
     * 面積SQL生成と操作履歴記録に必要な依存を設定する。
     *
     * @param generationService 国土地理院CSVからSQLを生成するサービス
     * @param operationLogRecorder 面積SQL生成処理を操作履歴へ記録するクラス
     */
    public AreaSqlGeneratorController(
            AreaSqlGenerationService generationService,
            OperationLogRecorder operationLogRecorder) {
        this.generationService = generationService;
        this.operationLogRecorder = operationLogRecorder;
    }

    /**
     * 面積SQL生成画面の入力フォームを表示する。
     *
     * @param form 調査日と登録者名を保持する生成条件
     * @return 面積SQL生成テンプレート名
     */
    @GetMapping("/area-sql")
    public String index(@ModelAttribute("form") SqlGenerationForm form) {
        return "index";
    }

    /**
     * 入力された調査日と登録者名から面積登録SQLを生成してダウンロードする。
     *
     * @param form 調査日と登録者名を含む生成条件
     * @param bindingResult フォームバリデーションの結果
     * @return 成功時はSQL本文とヘッダー、失敗時はエラー付き生成画面
     */
    @PostMapping("/generate")
    public Object generate(
            @Valid @ModelAttribute("form") SqlGenerationForm form,
            BindingResult bindingResult) {
        if (bindingResult.hasErrors()) {
            return errorPage(form, HttpStatus.BAD_REQUEST, "入力内容を確認してください。");
        }

        try {
            GeneratedSql generated = generationService.generate(
                    form.getSurveyDate(), form.getUserName().trim());
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(new MediaType("text", "plain", StandardCharsets.UTF_8));
            headers.setContentDisposition(ContentDisposition.attachment()
                    .filename(generated.fileName(), StandardCharsets.UTF_8)
                    .build());
            headers.add("X-Generated-Row-Count", Integer.toString(generated.rowCount()));
            headers.add("X-Source-CSV", generated.csvUrl());
            operationLogRecorder.record(
                    "area",
                    "面積SQL",
                    "国土地理院CSV取得・SQL生成",
                    "success",
                    "完了",
                    form.getSurveyDate() + " / " + generated.rowCount() + "件",
                    generated.fileName(),
                    "");
            return new ResponseEntity<>(
                    generated.content().getBytes(StandardCharsets.UTF_8),
                    headers,
                    HttpStatus.OK);
        } catch (IllegalArgumentException exception) {
            operationLogRecorder.record(
                    "area", "面積SQL", "国土地理院CSV取得・SQL生成",
                    "failure", "失敗", "入力内容または取得対象に問題があります。",
                    "", exception.getMessage());
            return errorPage(form, HttpStatus.BAD_REQUEST, exception.getMessage());
        } catch (IOException exception) {
            operationLogRecorder.record(
                    "area", "面積SQL", "国土地理院CSV取得・SQL生成",
                    "failure", "失敗", "国土地理院からの取得に失敗しました。",
                    "", exception.getMessage());
            return errorPage(
                    form,
                    HttpStatus.BAD_GATEWAY,
                    "国土地理院のCSVを取得できませんでした。時間をおいて再度お試しください。");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            operationLogRecorder.record(
                    "area", "面積SQL", "国土地理院CSV取得・SQL生成",
                    "failure", "失敗", "処理が中断されました。",
                    "", "処理が中断されました");
            return errorPage(
                    form,
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "処理が中断されました。もう一度お試しください。");
        }
    }

    /**
     * 指定したHTTPステータスとエラー内容を付けた面積SQL生成画面を作成する。
     *
     * @param form 入力済みの生成条件
     * @param status レスポンスに設定するHTTPステータス
     * @param message 画面へ表示するエラー内容
     * @return エラー内容を設定したモデル・ビュー
     */
    private ModelAndView errorPage(
            SqlGenerationForm form,
            HttpStatus status,
            String message) {
        ModelAndView modelAndView = new ModelAndView("index", status);
        modelAndView.addObject("form", form);
        modelAndView.addObject("errorMessage", message);
        return modelAndView;
    }
}

