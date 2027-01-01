package jp.co.demo.gsi.n03.entity;

/**
 * N03行政区域データに含まれる都道府県のコードと名称。
 *
 * @param code 都道府県コード（2桁）
 * @param name 都道府県名
 */
public record N03Prefecture(String code, String name) {
}

