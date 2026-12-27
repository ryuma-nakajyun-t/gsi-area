CREATE DATABASE IF NOT EXISTS prefdb
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

USE prefdb;
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS tbl_jma_weather_download (
    station_code VARCHAR(12) NOT NULL COMMENT '気象庁の観測所コード',
    station_name VARCHAR(80) NOT NULL COMMENT '観測所名',
    region_code VARCHAR(2) NOT NULL COMMENT '気象庁の地域コード',
    start_date DATE NOT NULL COMMENT '取得期間の開始日',
    end_date DATE NOT NULL COMMENT '取得期間の終了日',
    element_codes VARCHAR(100) NOT NULL COMMENT '取得した気象項目コード（昇順・カンマ区切り）',
    file_name VARCHAR(255) NOT NULL COMMENT '気象庁から取得したCSVまたはZIPのファイル名',
    content_type VARCHAR(100) NOT NULL COMMENT '保存ファイルのMIMEタイプ',
    file_content MEDIUMBLOB NOT NULL COMMENT '気象庁から取得したCSVまたはZIPの内容',
    downloaded_at DATETIME NOT NULL COMMENT '取得・更新日時',
    PRIMARY KEY (station_code, start_date, end_date, element_codes),
    KEY idx_jma_weather_download_period (start_date, end_date),
    KEY idx_jma_weather_download_region (region_code, station_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='気象庁から取得した観測所別気象データファイル';
