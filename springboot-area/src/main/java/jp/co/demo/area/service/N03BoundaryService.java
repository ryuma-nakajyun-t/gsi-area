package jp.co.demo.area.service;

import java.util.List;

import org.springframework.stereotype.Service;

import jp.co.demo.area.entity.N03FeatureCollection;
import jp.co.demo.area.entity.N03Prefecture;
import jp.co.demo.area.repository.N03BoundaryRepository;

/**
 * N03行政区域GeoJSONデータの検索と地図表示用データ変換を担当するサービス。
 */
@Service
public class N03BoundaryService {

    private final N03BoundaryRepository n03BoundaryRepository;

    public N03BoundaryService(N03BoundaryRepository n03BoundaryRepository) {
        this.n03BoundaryRepository = n03BoundaryRepository;
    }

    public List<N03Prefecture> findPrefectures() {
        return n03BoundaryRepository.findPrefectures();
    }

    public N03FeatureCollection findByPrefectureCode(String prefectureCode) {
        return n03BoundaryRepository.findByPrefectureCode(prefectureCode);
    }
}
