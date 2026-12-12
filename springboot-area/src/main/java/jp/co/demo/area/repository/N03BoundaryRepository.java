package jp.co.demo.area.repository;

import java.util.List;

import jp.co.demo.area.entity.N03FeatureCollection;
import jp.co.demo.area.entity.N03Prefecture;

public interface N03BoundaryRepository {

    List<N03Prefecture> findPrefectures();

    N03FeatureCollection findByPrefectureCode(String prefectureCode);
}
