-- Add human-readable descriptions to every table and column in prefdb.
USE prefdb;
SET NAMES utf8mb4;

ALTER TABLE tbl_prefecture
    COMMENT = '都道府県の基本情報',
    MODIFY COLUMN prefecture_code INT NOT NULL COMMENT '都道府県コード（1～47）',
    MODIFY COLUMN prefecture_name VARCHAR(20) NOT NULL COMMENT '都道府県名',
    MODIFY COLUMN source_code VARCHAR(50) NOT NULL COMMENT '都道府県データの取得元識別コード',
    MODIFY COLUMN is_deleted TINYINT(1) NOT NULL DEFAULT 0 COMMENT '論理削除フラグ（0:有効、1:削除）',
    MODIFY COLUMN created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'レコード作成日時',
    MODIFY COLUMN created_by VARCHAR(50) DEFAULT NULL COMMENT 'レコード作成者',
    MODIFY COLUMN updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'レコード最終更新日時',
    MODIFY COLUMN updated_by VARCHAR(50) DEFAULT NULL COMMENT 'レコード最終更新者';

ALTER TABLE tbl_prefecture_capital
    COMMENT = '都道府県庁所在地の市区名と座標',
    MODIFY COLUMN prefecture_code INT NOT NULL COMMENT '対象都道府県コード（主キー・外部キー）',
    MODIFY COLUMN city_name VARCHAR(50) NOT NULL COMMENT '都道府県庁所在地の市区名',
    MODIFY COLUMN latitude DECIMAL(10, 7) NOT NULL COMMENT '所在地の緯度（十進度）',
    MODIFY COLUMN longitude DECIMAL(10, 7) NOT NULL COMMENT '所在地の経度（十進度）';

ALTER TABLE tbl_local_government
    COMMENT = '都道府県・市区町村の基本情報',
    MODIFY COLUMN local_government_code VARCHAR(5) NOT NULL COMMENT '自治体を識別する標準地域コード',
    MODIFY COLUMN prefecture_code INT NOT NULL COMMENT '所属都道府県コード',
    MODIFY COLUMN unit_type ENUM('PREFECTURE', 'MUNICIPALITY') NOT NULL COMMENT '自治体の区分',
    MODIFY COLUMN unit_name VARCHAR(50) NOT NULL COMMENT '都道府県名または市区町村名';

ALTER TABLE tbl_area_survey
    COMMENT = '調査日ごとの面積調査出典',
    MODIFY COLUMN survey_date DATE NOT NULL COMMENT '面積調査の実施日（主キー）',
    MODIFY COLUMN source_name VARCHAR(100) NOT NULL COMMENT '面積調査の出典名',
    MODIFY COLUMN source_url VARCHAR(500) NOT NULL COMMENT '面積調査の出典URL';

ALTER TABLE tbl_area
    COMMENT = '自治体別・調査日別の面積データ',
    MODIFY COLUMN local_government_code VARCHAR(5) NOT NULL COMMENT '面積を計上する自治体コード',
    MODIFY COLUMN survey_date DATE NOT NULL COMMENT '面積調査日',
    MODIFY COLUMN area_km2 DECIMAL(10, 2) DEFAULT NULL COMMENT '面積（平方キロメートル）',
    MODIFY COLUMN area_note VARCHAR(100) DEFAULT NULL COMMENT '面積調査に付随する備考',
    MODIFY COLUMN created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'レコード作成日時',
    MODIFY COLUMN created_by VARCHAR(50) NOT NULL COMMENT 'レコード作成者',
    MODIFY COLUMN updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT 'レコード最終更新日時',
    MODIFY COLUMN updated_by VARCHAR(50) NOT NULL COMMENT 'レコード最終更新者';

SELECT COUNT(*) AS tables_missing_comments
FROM information_schema.tables
WHERE table_schema = 'prefdb'
  AND table_type = 'BASE TABLE'
  AND table_comment = '';

SELECT COUNT(*) AS columns_missing_comments
FROM information_schema.columns
WHERE table_schema = 'prefdb'
  AND column_comment = '';
