CREATE DATABASE IF NOT EXISTS prefdb
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

USE prefdb;
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS tbl_area_survey (
    survey_date DATE NOT NULL COMMENT '面積調査の実施日（主キー）',
    source_name VARCHAR(100) NOT NULL COMMENT '面積調査の出典名',
    source_url VARCHAR(500) NOT NULL COMMENT '面積調査の出典URL',
    PRIMARY KEY (survey_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='調査日ごとの面積調査出典';

CREATE TABLE IF NOT EXISTS tbl_local_government (
    local_government_code VARCHAR(5) NOT NULL COMMENT '自治体を識別する標準地域コード',
    prefecture_code INT NOT NULL COMMENT '所属都道府県コード',
    unit_type ENUM('PREFECTURE', 'MUNICIPALITY') NOT NULL COMMENT '自治体の区分',
    unit_name VARCHAR(50) NOT NULL COMMENT '都道府県名または市区町村名',
    PRIMARY KEY (local_government_code),
    CONSTRAINT fk_local_government_prefecture
        FOREIGN KEY (prefecture_code)
        REFERENCES tbl_prefecture (prefecture_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='都道府県・市区町村の基本情報';

CREATE TABLE IF NOT EXISTS tbl_area (
    local_government_code VARCHAR(5) NOT NULL COMMENT '面積を計上する自治体コード',
    survey_date DATE NOT NULL COMMENT '面積調査日',
    area_km2 DECIMAL(10, 2) NULL COMMENT '面積（平方キロメートル）',
    area_note VARCHAR(100) NULL COMMENT '面積調査に付随する備考',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'レコード作成日時',
    created_by VARCHAR(50) NOT NULL COMMENT 'レコード作成者',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT 'レコード最終更新日時',
    updated_by VARCHAR(50) NOT NULL COMMENT 'レコード最終更新者',
    PRIMARY KEY (local_government_code, survey_date),
    CONSTRAINT fk_area_local_government
        FOREIGN KEY (local_government_code)
        REFERENCES tbl_local_government (local_government_code),
    CONSTRAINT fk_area_survey
        FOREIGN KEY (survey_date)
        REFERENCES tbl_area_survey (survey_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='自治体別・調査日別の面積データ';

CREATE TABLE IF NOT EXISTS tbl_area_snapshot (
    survey_date DATE NOT NULL COMMENT '面積調査日',
    report_row INT NOT NULL COMMENT '面積調PDFに記載された行番号',
    local_government_code VARCHAR(5) NOT NULL COMMENT 'PDFに記載された標準地域コード',
    prefecture_code INT NOT NULL COMMENT '所属都道府県コード',
    unit_type ENUM('PREFECTURE', 'MUNICIPALITY') NOT NULL COMMENT '自治体の区分',
    unit_name VARCHAR(50) NOT NULL COMMENT '調査日時点の都道府県名または市区町村名',
    area_km2 DECIMAL(10, 2) NULL COMMENT '面積（平方キロメートル）',
    area_note VARCHAR(100) NULL COMMENT '面積調査に付随する備考',
    PRIMARY KEY (survey_date, report_row),
    KEY idx_area_snapshot_code (survey_date, local_government_code),
    KEY idx_area_snapshot_prefecture (survey_date, prefecture_code),
    CONSTRAINT fk_area_snapshot_survey
        FOREIGN KEY (survey_date)
        REFERENCES tbl_area_survey (survey_date),
    CONSTRAINT fk_area_snapshot_prefecture
        FOREIGN KEY (prefecture_code)
        REFERENCES tbl_prefecture (prefecture_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='過去の面積調PDFに記載された自治体情報の履歴';
