package jp.co.demo.area.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import jp.co.demo.area.entity.Area;
import jp.co.demo.area.repository.AreaRepository;

/**
 * 面積データの検索条件構築とリポジトリ呼び出しを担当するサービス実装。
 */
@Service
public class AreaServiceImpl implements AreaService {

    private final AreaRepository areaRepository;

    public AreaServiceImpl(AreaRepository areaRepository) {
        this.areaRepository = areaRepository;
    }

    @Override
    public List<Area> findLatestSurvey() {
        return areaRepository.findLatestSurvey();
    }

    @Override
    public List<LocalDate> findSurveyDates() {
        return areaRepository.findSurveyDates();
    }

    @Override
    public List<String> findPrefectureNames() {
        return areaRepository.findPrefectureNames();
    }

    @Override
    public List<Area> findAreas(LocalDate surveyDate, String prefectureName, String keyword) {
        return areaRepository.findAreas(surveyDate, prefectureName, keyword);
    }

    @Override
    public Optional<Area> findArea(
            String localGovernmentCode, LocalDate surveyDate, Integer reportRow) {
        return areaRepository.findArea(localGovernmentCode, surveyDate, reportRow);
    }
}
