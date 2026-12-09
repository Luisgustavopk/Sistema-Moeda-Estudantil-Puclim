ALTER TABLE advantages
    ADD COLUMN additional_benefits VARCHAR(8192);

ALTER TABLE coupons
    MODIFY COLUMN benefit_snapshot VARCHAR(8192);

CREATE TABLE cashback_promises (
    id VARCHAR(36) NOT NULL PRIMARY KEY,
    coupon_id VARCHAR(36) NOT NULL,
    additional_key VARCHAR(80) NOT NULL,
    amount BIGINT NOT NULL,
    description VARCHAR(255) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    confirmed_at DATETIME(6),
    invalidated_at DATETIME(6),
    CONSTRAINT fk_cashback_coupon FOREIGN KEY (coupon_id) REFERENCES coupons(id),
    CONSTRAINT uk_cashback_coupon_additional UNIQUE (coupon_id, additional_key),
    INDEX ix_cashback_status (status, coupon_id)
);
