USE prefdb;
SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS migrate_isj_normalization;
DELIMITER //
CREATE PROCEDURE migrate_isj_normalization()
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'prefdb'
          AND table_name = 'tbl_isj_address'
          AND column_name = 'isj_id'
    ) THEN
        RENAME TABLE tbl_isj_address TO tbl_isj_address_legacy;
    END IF;
END //
DELIMITER ;
CALL migrate_isj_normalization();
DROP PROCEDURE migrate_isj_normalization;

CREATE TABLE IF NOT EXISTS tbl_isj_prefecture (
    prefecture_code VARCHAR(2) NOT NULL,
    prefecture_name VARCHAR(50) NOT NULL,
    PRIMARY KEY (prefecture_code),
    UNIQUE KEY uq_isj_prefecture_name (prefecture_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='位置参照情報の都道府県マスター';

CREATE TABLE IF NOT EXISTS tbl_isj_municipality (
    local_government_code VARCHAR(5) NOT NULL,
    prefecture_code VARCHAR(2) NOT NULL,
    local_government_name VARCHAR(100) NOT NULL,
    PRIMARY KEY (local_government_code),
    KEY idx_isj_municipality_prefecture (prefecture_code),
    CONSTRAINT fk_isj_municipality_prefecture
        FOREIGN KEY (prefecture_code)
        REFERENCES tbl_isj_prefecture (prefecture_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='位置参照情報の市区町村マスター';

CREATE TABLE IF NOT EXISTS tbl_isj_address (
    address_id BIGINT NOT NULL AUTO_INCREMENT,
    local_government_code VARCHAR(5) NULL,
    choaza_name VARCHAR(300) NULL,
    minor_name VARCHAR(300) NULL,
    block_number VARCHAR(100) NULL,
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
    location_id BIGINT NOT NULL AUTO_INCREMENT,
    address_id BIGINT NOT NULL,
    survey_year VARCHAR(20) NOT NULL,
    level VARCHAR(20) NOT NULL,
    latitude DECIMAL(10, 7) NOT NULL,
    longitude DECIMAL(10, 7) NOT NULL,
    source_file_name VARCHAR(300) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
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

DROP PROCEDURE IF EXISTS migrate_isj_rows;
DELIMITER //
CREATE PROCEDURE migrate_isj_rows()
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.tables
        WHERE table_schema = 'prefdb'
          AND table_name = 'tbl_isj_address_legacy'
    ) THEN
        INSERT IGNORE INTO tbl_isj_prefecture (prefecture_code, prefecture_name)
        SELECT DISTINCT prefecture_code, prefecture_name
        FROM tbl_isj_address_legacy
        WHERE prefecture_code IS NOT NULL
          AND prefecture_name IS NOT NULL;

        INSERT IGNORE INTO tbl_isj_municipality
            (local_government_code, prefecture_code, local_government_name)
        SELECT DISTINCT legacy.local_government_code,
                        COALESCE(legacy.prefecture_code,
                                 LEFT(legacy.local_government_code, 2)),
                        legacy.local_government_name
        FROM tbl_isj_address_legacy AS legacy
        JOIN tbl_isj_prefecture AS prefecture
          ON prefecture.prefecture_code =
             COALESCE(legacy.prefecture_code,
                      LEFT(legacy.local_government_code, 2))
        WHERE legacy.local_government_code IS NOT NULL
          AND legacy.local_government_name IS NOT NULL;

        INSERT IGNORE INTO tbl_isj_municipality
            (local_government_code, prefecture_code, local_government_name)
        SELECT DISTINCT municipality.local_government_code,
                        municipality.prefecture_code,
                        municipality.unit_name
        FROM tbl_isj_address_legacy AS legacy
        JOIN tbl_local_government AS municipality
          ON municipality.unit_name = legacy.local_government_name
         AND municipality.prefecture_code = legacy.prefecture_code
        WHERE municipality.unit_type = 'MUNICIPALITY';

        INSERT INTO tbl_isj_address (local_government_code, choaza_name)
        SELECT DISTINCT COALESCE(legacy.local_government_code,
                                 municipality.local_government_code),
                        legacy.address
        FROM tbl_isj_address_legacy AS legacy
        LEFT JOIN tbl_local_government AS municipality
          ON municipality.unit_name = legacy.local_government_name
         AND municipality.prefecture_code = legacy.prefecture_code
         AND municipality.unit_type = 'MUNICIPALITY'
        WHERE legacy.address IS NOT NULL
          AND NOT EXISTS (
              SELECT 1
              FROM tbl_isj_address AS address
              WHERE address.local_government_code <=>
                    COALESCE(legacy.local_government_code,
                             municipality.local_government_code)
                AND address.choaza_name <=> legacy.address
                AND address.minor_name IS NULL
                AND address.block_number IS NULL
          );

        INSERT IGNORE INTO tbl_isj_location
            (address_id, survey_year, level, latitude, longitude, source_file_name)
        SELECT address.address_id,
               legacy.survey_year,
               legacy.level,
               legacy.latitude,
               legacy.longitude,
               legacy.source_file_name
        FROM tbl_isj_address_legacy AS legacy
        LEFT JOIN tbl_local_government AS municipality
          ON municipality.unit_name = legacy.local_government_name
         AND municipality.prefecture_code = legacy.prefecture_code
         AND municipality.unit_type = 'MUNICIPALITY'
        JOIN tbl_isj_address AS address
          ON address.local_government_code <=>
             COALESCE(legacy.local_government_code,
                      municipality.local_government_code)
         AND address.choaza_name <=> legacy.address
         AND address.minor_name IS NULL
         AND address.block_number IS NULL
        WHERE legacy.latitude IS NOT NULL
          AND legacy.longitude IS NOT NULL;
    END IF;
END //
DELIMITER ;
CALL migrate_isj_rows();
DROP PROCEDURE migrate_isj_rows;
