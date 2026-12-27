package jp.co.demo.area.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import jp.co.demo.area.entity.Area;

public interface AreaService {

    List<Area> findLatestSurvey();

    List<LocalDate> findSurveyDates();

    List<String> findPrefectureNames();

    List<Area> findAreas(LocalDate surveyDate, String prefectureName, String keyword);

    Optional<Area> findArea(String localGovernmentCode, LocalDate surveyDate, Integer reportRow);
}
