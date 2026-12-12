package jp.co.demo.area.service;

import java.util.List;

import jp.co.demo.area.entity.Area;

public interface AreaService {

    List<Area> findLatestSurvey();
}
