package jp.co.demo.gsi.controller;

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
import jp.co.demo.gsi.model.SqlGenerationForm;
import jp.co.demo.gsi.service.AreaSqlGenerationService;
import jp.co.demo.gsi.service.GeneratedSql;

@Controller
public class AreaSqlGeneratorController {

    private final AreaSqlGenerationService generationService;

    /**
     * インスタンスを初期化する。
     */
    public AreaSqlGeneratorController(AreaSqlGenerationService generationService) {
        this.generationService = generationService;
    }

    @GetMapping("/")
    /**
     * 指定処理を実行する。
     */
    public String index(@ModelAttribute("form") SqlGenerationForm form) {
        return "index";
    }

    @PostMapping("/generate")
    /**
     * Generates the result data.
     */
    public Object generate(
            @Valid @ModelAttribute("form") SqlGenerationForm form,
            BindingResult bindingResult) {
        if (bindingResult.hasErrors()) {
            /**
             * 指定処理を実行する。
             */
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
            return new ResponseEntity<>(
                    generated.content().getBytes(StandardCharsets.UTF_8),
                    headers,
                    HttpStatus.OK);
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
                    "国土地理院のCSVを取得できませんでした。時間をおいて再度お試しください。");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return errorPage(
                    form,
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "処理が中断されました。もう一度お試しください。");
        }
    }

    /**
     * 指定処理を実行する。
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

