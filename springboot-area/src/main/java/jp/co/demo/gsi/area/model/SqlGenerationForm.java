package jp.co.demo.gsi.area.model;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 面積登録SQL生成画面から送信される調査日と登録者名。
 */
public class SqlGenerationForm {

    @NotNull(message = "調査日を入力してください")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate surveyDate = LocalDate.of(2026, 7, 1);

    @NotBlank(message = "登録者名を入力してください")
    @Size(max = 50, message = "登録者名は50文字以内で入力してください")
    private String userName = "master";

    /**
     * SQL生成対象の調査日を返す。
     *
     * @return 面積調査日
     */
    public LocalDate getSurveyDate() {
        return surveyDate;
    }

    /**
     * SQL生成対象の調査日を設定する。
     *
     * @param surveyDate 面積調査日
     */
    public void setSurveyDate(LocalDate surveyDate) {
        this.surveyDate = surveyDate;
    }

    /**
     * SQLに記録する登録者名を返す。
     *
     * @return 登録者名
     */
    public String getUserName() {
        return userName;
    }

    /**
     * SQLに記録する登録者名を設定する。
     *
     * @param userName 登録者名
     */
    public void setUserName(String userName) {
        this.userName = userName;
    }
}

