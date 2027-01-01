package jp.co.demo.gsi.n03.entity;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 地図表示用のGeoJSON FeatureCollection。
 *
 * @param type GeoJSONオブジェクトの種別（{@code FeatureCollection}）
 * @param features 都道府県内の行政区域フィーチャー
 */
public record N03FeatureCollection(String type, List<Feature> features) {

    /**
     * GeoJSONの行政区域フィーチャー。
     *
     * @param type GeoJSONオブジェクトの種別（{@code Feature}）
     * @param geometry 行政区域のGeoJSONジオメトリ
     * @param properties 地図表示に使う行政区域の属性
     */
    public record Feature(String type, JsonNode geometry, Properties properties) {
    }

    /**
     * 行政区域の名称と標準地域コード。
     *
     * @param name 行政区域名
     * @param administrativeAreaCode 標準地域コード
     */
    public record Properties(String name, String administrativeAreaCode) {
    }
}

