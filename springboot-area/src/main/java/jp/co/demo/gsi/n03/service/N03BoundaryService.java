package jp.co.demo.gsi.n03.service;

import java.util.List;

import org.springframework.stereotype.Service;

import jp.co.demo.gsi.n03.entity.N03FeatureCollection;
import jp.co.demo.gsi.n03.entity.N03Prefecture;
import jp.co.demo.gsi.n03.repository.N03BoundaryRepository;

/**
 * N03行政区域GeoJSONデータの検索と地図表示用データ変換を担当するサービス。
 */
@Service
public class N03BoundaryService {

    private final N03BoundaryRepository n03BoundaryRepository;

    /**
     * 行政区域を検索するリポジトリを設定する。
     *
     * @param n03BoundaryRepository N03境界データの検索リポジトリ
     */
    public N03BoundaryService(N03BoundaryRepository n03BoundaryRepository) {
        this.n03BoundaryRepository = n03BoundaryRepository;
    }

    /**
     * 地図の地域選択に使う都道府県一覧を取得する。
     *
     * @return 都道府県コードと名称の一覧
     */
    public List<N03Prefecture> findPrefectures() {
        return n03BoundaryRepository.findPrefectures();
    }

    /**
     * 指定都道府県の行政区域をGeoJSON形式で取得する。
     *
     * @param prefectureCode 2桁の都道府県コード
     * @return 指定都道府県のGeoJSON FeatureCollection
     */
    public N03FeatureCollection findByPrefectureCode(String prefectureCode) {
        return n03BoundaryRepository.findByPrefectureCode(prefectureCode);
    }
}

