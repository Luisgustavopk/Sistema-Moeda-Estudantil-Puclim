ALTER TABLE advantages
    MODIFY COLUMN additional_benefits TEXT;

ALTER TABLE coupons
    MODIFY COLUMN benefit_snapshot TEXT;

-- Additional benefit keys use ASCII and are compared case-sensitively by the API.
ALTER TABLE cashback_promises
    MODIFY COLUMN additional_key VARCHAR(80) CHARACTER SET ascii COLLATE ascii_bin NOT NULL;
