package jp.co.demo.gsi.n03.repository;

import java.util.List;

import jp.co.demo.gsi.n03.entity.N03FeatureCollection;
import jp.co.demo.gsi.n03.entity.N03Prefecture;

/**
 * N03行政区域テーブルから都道府県一覧とGeoJSON境界を取得する。
 */
public interface N03BoundaryRepository {

    /**
     * N03境界データに含まれる都道府県コードと名称をコード順に取得する。
     *
     * @return 都道府県のコード・名称一覧
     */
    List<N03Prefecture> findPrefectures();

    /**
     * 指定都道府県コードに属する行政区域をGeoJSON FeatureCollectionとして取得する。
     *
     * @param prefectureCode 2桁の都道府県コード
     * @return 対象都道府県の行政区域フィーチャー。該当区域がなければ空のコレクション
     */
    N03FeatureCollection findByPrefectureCode(String prefectureCode);
}

