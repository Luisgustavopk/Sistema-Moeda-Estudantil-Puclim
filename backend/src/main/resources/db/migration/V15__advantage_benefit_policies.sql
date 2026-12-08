ALTER TABLE advantages
    ADD COLUMN benefit_policy VARCHAR(4096),
    ADD COLUMN benefit_version INT NOT NULL DEFAULT 1;

ALTER TABLE coupons
    ADD COLUMN benefit_snapshot VARCHAR(1024);
