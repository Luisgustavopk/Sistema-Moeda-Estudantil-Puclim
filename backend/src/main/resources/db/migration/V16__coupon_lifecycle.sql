ALTER TABLE advantages ADD COLUMN validity_seconds BIGINT;

ALTER TABLE coupons
    ADD COLUMN lifecycle_managed BIT NOT NULL DEFAULT b'0',
    ADD COLUMN expires_at DATETIME(6),
    ADD COLUMN closed_at DATETIME(6),
    ADD INDEX ix_coupon_expiration (status, expires_at, code);
