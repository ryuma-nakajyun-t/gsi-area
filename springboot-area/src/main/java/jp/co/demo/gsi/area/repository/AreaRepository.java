package jp.co.demo.gsi.area.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import jp.co.demo.gsi.area.entity.Area;

/**
 * 面積データ、調査日、都道府県情報への検索アクセスを定義する。
 */
public interface AreaRepository {

    /**
     * 最新調査日の都道府県・市区町村面積一覧を取得する。
     *
     * @return 最新調査日の面積一覧
     */
    List<Area> findLatestSurvey();

    /**
     * 面積データが登録されている調査日を新しい順に取得する。
     *
     * @return 登録済み調査日一覧
     */
    List<LocalDate> findSurveyDates();

    /**
     * 面積データで使用されている都道府県名を取得する。
     *
     * @return 都道府県名一覧
     */
    List<String> findPrefectureNames();

    /**
     * 調査日、都道府県名、自治体名またはコードで面積一覧を絞り込む。
     *
     * @param surveyDate 調査日。{@code null} の場合は全調査日
     * @param prefectureName 都道府県名。{@code null} または空欄の場合は全都道府県
     * @param keyword 自治体名または標準地域コードの部分一致条件。空欄の場合は無条件
     * @return 条件に一致する面積一覧
     */
    List<Area> findAreas(LocalDate surveyDate, String prefectureName, String keyword);

    /**
     * 自治体コードと調査日で面積を検索し、必要に応じて報告書行番号も照合する。
     *
     * @param localGovernmentCode 5桁の標準地域コード
     * @param surveyDate 面積調査日
     * @param reportRow PDF報告書の行番号。{@code null} の場合は行番号で絞り込まない
     * @return 一致する面積。見つからない場合は空
     */
    Optional<Area> findArea(String localGovernmentCode, LocalDate surveyDate, Integer reportRow);
}

