USE prefdb;
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS tbl_isj_download (
    download_id BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ダウンロード履歴ID',
    source_url VARCHAR(1000) NOT NULL COMMENT '取得元URL',
    survey_year VARCHAR(20) NOT NULL COMMENT 'データ整備年度',
    level VARCHAR(20) NOT NULL COMMENT 'gaikuまたはchoaza',
    prefecture_code VARCHAR(2) NULL COMMENT '都道府県コード',
    status VARCHAR(20) NOT NULL COMMENT '処理状態',
    archive_path VARCHAR(500) NULL COMMENT '保存したZIPパス',
    source_file_name VARCHAR(300) NULL COMMENT '元ファイル名',
    imported_count INT NOT NULL DEFAULT 0 COMMENT '登録件数',
    error_message VARCHAR(1000) NULL COMMENT 'エラー内容',
    started_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '開始日時',
    finished_at DATETIME NULL COMMENT '終了日時',
    PRIMARY KEY (download_id),
    KEY idx_isj_download_status (status),
    KEY idx_isj_download_year_level (survey_year, level)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='位置参照情報のダウンロード履歴';

CREATE TABLE IF NOT EXISTS tbl_isj_prefecture (
    prefecture_code VARCHAR(2) NOT NULL COMMENT '都道府県コード',
    prefecture_name VARCHAR(50) NOT NULL COMMENT '都道府県名',
    PRIMARY KEY (prefecture_code),
    UNIQUE KEY uq_isj_prefecture_name (prefecture_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='位置参照情報の都道府県マスター';

CREATE TABLE IF NOT EXISTS tbl_isj_municipality (
    local_government_code VARCHAR(5) NOT NULL COMMENT '市区町村コード',
    prefecture_code VARCHAR(2) NOT NULL COMMENT '所属都道府県コード',
    local_government_name VARCHAR(100) NOT NULL COMMENT '市区町村名',
    PRIMARY KEY (local_government_code),
    KEY idx_isj_municipality_prefecture (prefecture_code),
    CONSTRAINT fk_isj_municipality_prefecture
        FOREIGN KEY (prefecture_code)
        REFERENCES tbl_isj_prefecture (prefecture_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='位置参照情報の市区町村マスター';

CREATE TABLE IF NOT EXISTS tbl_isj_address (
    address_id BIGINT NOT NULL AUTO_INCREMENT COMMENT '正規化住所ID',
    local_government_code VARCHAR(5) NULL COMMENT '市区町村コード',
    choaza_name VARCHAR(300) NULL COMMENT '大字・丁目名',
    minor_name VARCHAR(300) NULL COMMENT '小字・通称名',
    block_number VARCHAR(100) NULL COMMENT '街区符号・地番',
    PRIMARY KEY (address_id),
    UNIQUE KEY uq_isj_address (
        local_government_code, choaza_name, minor_name, block_number
    ),
    KEY idx_isj_address_name (choaza_name),
    CONSTRAINT fk_isj_address_municipality
        FOREIGN KEY (local_government_code)
        REFERENCES tbl_isj_municipality (local_government_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='重複を排除した位置参照住所マスター';

CREATE TABLE IF NOT EXISTS tbl_isj_location (
    location_id BIGINT NOT NULL AUTO_INCREMENT COMMENT '代表点ID',
    address_id BIGINT NOT NULL COMMENT '正規化住所ID',
    survey_year VARCHAR(20) NOT NULL COMMENT 'データ整備年度',
    level VARCHAR(20) NOT NULL COMMENT 'gaikuまたはchoaza',
    latitude DECIMAL(10, 7) NOT NULL COMMENT '緯度',
    longitude DECIMAL(10, 7) NOT NULL COMMENT '経度',
    source_file_name VARCHAR(300) NULL COMMENT '元CSVファイル名',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '登録日時',
    PRIMARY KEY (location_id),
    UNIQUE KEY uq_isj_location (
        address_id, survey_year, level, latitude, longitude
    ),
    KEY idx_isj_location_year_level (survey_year, level),
    KEY idx_isj_location_coordinate (latitude, longitude),
    CONSTRAINT fk_isj_location_address
        FOREIGN KEY (address_id)
        REFERENCES tbl_isj_address (address_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='位置参照情報の代表点';
