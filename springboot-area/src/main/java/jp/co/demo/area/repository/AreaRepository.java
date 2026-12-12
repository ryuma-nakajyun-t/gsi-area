package jp.co.demo.area.repository;

import java.util.List;

import jp.co.demo.area.entity.Area;

public interface AreaRepository {

    List<Area> findLatestSurvey();
}
