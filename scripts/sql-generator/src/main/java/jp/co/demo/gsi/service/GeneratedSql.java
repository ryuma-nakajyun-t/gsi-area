package jp.co.demo.gsi.service;

/**
 * Generates the result data.
 */
public record GeneratedSql(String fileName, String content, int rowCount, String csvUrl) {
}
