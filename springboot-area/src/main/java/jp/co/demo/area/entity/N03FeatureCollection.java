package jp.co.demo.area.entity;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;

public record N03FeatureCollection(String type, List<Feature> features) {

    public record Feature(String type, JsonNode geometry, Properties properties) {
    }

    public record Properties(String name, String administrativeAreaCode) {
    }
}
