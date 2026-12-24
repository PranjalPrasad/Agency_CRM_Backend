CREATE TABLE platform_plans (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    name       VARCHAR(80)  NOT NULL,
    status     VARCHAR(20)  NOT NULL,
    is_public  TINYINT(1)   NOT NULL,
    data       TEXT         NOT NULL,
    created_at DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_platform_plans_name UNIQUE (name)
);

CREATE TABLE agency_subscriptions (
    agency_id  BIGINT      NOT NULL,
    plan_id    BIGINT      NOT NULL,
    cycle      VARCHAR(10) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (agency_id),
    CONSTRAINT fk_subscription_agency FOREIGN KEY (agency_id) REFERENCES agencies (id),
    CONSTRAINT fk_subscription_plan FOREIGN KEY (plan_id) REFERENCES platform_plans (id)
);