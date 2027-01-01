-- Migrate the original denormalized tbl_area while preserving its rows.
-- Run once against the original schema after confirming the target tables do not exist.
USE prefdb;
SET
  NAMES utf8mb4;
CREATE TABLE tbl_area_survey (
    survey_date DATE NOT NULL COMMENT '面積調査の実施日（主キー）',
    source_name VARCHAR(100) NOT NULL COMMENT '面積調査の出典名',
    source_url VARCHAR(500) NOT NULL COMMENT '面積調査の出典URL',
    PRIMARY KEY (survey_date)
  ) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '調査日ごとの面積調査出典';
CREATE TABLE tbl_local_government (
    local_government_code VARCHAR(5) NOT NULL COMMENT '自治体を識別する標準地域コード',
    prefecture_code INT NOT NULL COMMENT '所属都道府県コード',
    unit_type ENUM('PREFECTURE', 'MUNICIPALITY') NOT NULL COMMENT '自治体の区分',
    unit_name VARCHAR(50) NOT NULL COMMENT '都道府県名または市区町村名',
    PRIMARY KEY (local_government_code),
    CONSTRAINT fk_local_government_prefecture FOREIGN KEY (prefecture_code) REFERENCES tbl_prefecture (prefecture_code)
  ) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '都道府県・市区町村の基本情報';
CREATE TABLE tbl_area_normalized (
    local_government_code VARCHAR(5) NOT NULL COMMENT '面積を計上する自治体コード',
    survey_date DATE NOT NULL COMMENT '面積調査日',
    area_km2 DECIMAL(10, 2) NULL COMMENT '面積（平方キロメートル）',
    area_note VARCHAR(100) NULL COMMENT '面積調査に付随する備考',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'レコード作成日時',
    created_by VARCHAR(50) NOT NULL COMMENT 'レコード作成者',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'レコード最終更新日時',
    updated_by VARCHAR(50) NOT NULL COMMENT 'レコード最終更新者',
    PRIMARY KEY (local_government_code, survey_date),
    CONSTRAINT fk_area_normalized_local_government FOREIGN KEY (local_government_code) REFERENCES tbl_local_government (local_government_code),
    CONSTRAINT fk_area_normalized_survey FOREIGN KEY (survey_date) REFERENCES tbl_area_survey (survey_date)
  ) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '自治体別・調査日別の面積データ';
-- A duplicate-key error here means a code or survey date has conflicting
  -- attributes across the old rows. The original tbl_area remains untouched.
INSERT INTO
  tbl_area_survey (survey_date, source_name, source_url)
SELECT
  DISTINCT survey_date,
  source_name,
  source_url
FROM
  tbl_area;
INSERT INTO
  tbl_local_government (
    local_government_code,
    prefecture_code,
    unit_type,
    unit_name
  )
SELECT
  DISTINCT local_government_code,
  prefecture_code,
  unit_type,
  unit_name
FROM
  tbl_area;
INSERT INTO
  tbl_area_normalized (
    local_government_code,
    survey_date,
    area_km2,
    area_note,
    created_at,
    created_by,
    updated_at,
    updated_by
  )
SELECT
  local_government_code,
  survey_date,
  area_km2,
  area_note,
  created_at,
  created_by,
  updated_at,
  updated_by
FROM
  tbl_area;
RENAME TABLE tbl_area TO tbl_area_legacy,
  tbl_area_normalized TO tbl_area;
SELECT
  (
    SELECT
      COUNT(*)
    FROM
      tbl_area_legacy
  ) AS legacy_rows,
  (
    SELECT
      COUNT(*)
    FROM
      tbl_area
  ) AS normalized_rows;