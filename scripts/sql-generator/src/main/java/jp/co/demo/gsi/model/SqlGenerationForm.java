package jp.co.demo.gsi.model;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class SqlGenerationForm {

    @NotNull(message = "調査日を入力してください")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate surveyDate = LocalDate.of(2026, 7, 1);

    @NotBlank(message = "登録者名を入力してください")
    @Size(max = 50, message = "登録者名は50文字以内で入力してください")
    private String userName = "master";

    /**
     * Retrieves the requested content.
     */
    public LocalDate getSurveyDate() {
        return surveyDate;
    }

    /**
     * 指定された値を設定する。
     */
    public void setSurveyDate(LocalDate surveyDate) {
        this.surveyDate = surveyDate;
    }

    /**
     * Retrieves the requested content.
     */
    public String getUserName() {
        return userName;
    }

    /**
     * 指定された値を設定する。
     */
    public void setUserName(String userName) {
        this.userName = userName;
    }
}

