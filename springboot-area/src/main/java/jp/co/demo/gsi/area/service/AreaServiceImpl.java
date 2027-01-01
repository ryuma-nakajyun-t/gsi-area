package jp.co.demo.gsi.area.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import jp.co.demo.gsi.area.entity.Area;
import jp.co.demo.gsi.area.repository.AreaRepository;

/**
 * 面積データの検索条件構築とリポジトリ呼び出しを担当するサービス実装。
 */
@Service
public class AreaServiceImpl implements AreaService {

    private final AreaRepository areaRepository;

    /**
     * 面積データの検索を委譲するリポジトリを設定する。
     *
     * @param areaRepository 面積データの検索リポジトリ
     */
    public AreaServiceImpl(AreaRepository areaRepository) {
        this.areaRepository = areaRepository;
    }

    @Override
    /**
     * リポジトリから最新調査日の面積一覧を取得する。
     *
     * @return 最新調査日の面積一覧
     */
    public List<Area> findLatestSurvey() {
        return areaRepository.findLatestSurvey();
    }

    @Override
    /**
     * リポジトリから登録済み調査日一覧を取得する。
     *
     * @return 登録済み調査日一覧
     */
    public List<LocalDate> findSurveyDates() {
        return areaRepository.findSurveyDates();
    }

    @Override
    /**
     * リポジトリから面積データで使用される都道府県名一覧を取得する。
     *
     * @return 都道府県名一覧
     */
    public List<String> findPrefectureNames() {
        return areaRepository.findPrefectureNames();
    }

    @Override
    /**
     * 調査日、都道府県名、キーワードをリポジトリへ渡して面積一覧を検索する。
     *
     * @param surveyDate 調査日。{@code null} の場合は全調査日
     * @param prefectureName 都道府県名。{@code null} または空欄の場合は無条件
     * @param keyword 自治体名またはコードの部分一致条件
     * @return 条件に一致する面積一覧
     */
    public List<Area> findAreas(LocalDate surveyDate, String prefectureName, String keyword) {
        return areaRepository.findAreas(surveyDate, prefectureName, keyword);
    }

    @Override
    /**
     * 自治体コード、調査日、任意の報告書行番号で面積を検索する。
     *
     * @param localGovernmentCode 標準地域コード
     * @param surveyDate 面積調査日
     * @param reportRow 報告書の行番号。{@code null} の場合は指定なし
     * @return 一致する面積。見つからない場合は空
     */
    public Optional<Area> findArea(
            String localGovernmentCode, LocalDate surveyDate, Integer reportRow) {
        return areaRepository.findArea(localGovernmentCode, surveyDate, reportRow);
    }
}

