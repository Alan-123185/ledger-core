-- Pay-Engine 建表脚本（MySQL 8.0+）
-- 约定：
--   1. 金额一律用 BIGINT 存「分」，禁止浮点/小数
--   2. 主键使用 BIGINT UNSIGNED 自增，业务单号单独加唯一索引
--   3. 不使用物理外键，关联关系由应用层保证
--   4. 枚举字段统一用 TINYINT，取值写在注释里

SET NAMES utf8mb4;

-- ============================================================
-- 基础表
-- ============================================================

CREATE TABLE IF NOT EXISTS `user` (
    `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `user_no`    VARCHAR(32)     NOT NULL COMMENT '用户编号',
    `user_name`  VARCHAR(64)     NOT NULL COMMENT '用户名',
    `status`     TINYINT         NOT NULL DEFAULT 1 COMMENT '状态：1 正常 0 禁用',
    `created_at` DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_no` (`user_no`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '用户';

CREATE TABLE IF NOT EXISTS `merchant` (
    `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `merchant_no`   VARCHAR(32)     NOT NULL COMMENT '商户编号',
    `merchant_name` VARCHAR(64)     NOT NULL COMMENT '商户名称',
    `status`        TINYINT         NOT NULL DEFAULT 1 COMMENT '状态：1 正常 0 禁用',
    `created_at`    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_merchant_no` (`merchant_no`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '商户';

-- ============================================================
-- 核心记账表
-- ============================================================

CREATE TABLE IF NOT EXISTS `account` (
    `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `account_no`   VARCHAR(32)     NOT NULL COMMENT '账户号',
    `owner_type`   TINYINT         NOT NULL COMMENT '归属类型：1 用户 2 商户 3 内部',
    `owner_id`     BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '归属 ID（user.id / merchant.id，内部户为 0）',
    `account_type` TINYINT         NOT NULL COMMENT '账户类型：1 用户余额 2 商户可用户 3 商户待结算 4 备付金 5 手续费收入',
    `direction`    TINYINT         NOT NULL COMMENT '余额方向：1 借 2 贷',
    `currency`     CHAR(3)         NOT NULL DEFAULT 'CNY' COMMENT '币种',
    `status`       TINYINT         NOT NULL DEFAULT 1 COMMENT '状态：1 正常 0 冻结/关闭',
    `created_at`   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_account_no` (`account_no`),
    UNIQUE KEY `uk_owner` (`owner_type`, `owner_id`, `account_type`, `currency`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '账户';

CREATE TABLE IF NOT EXISTS `account_balance` (
    `account_id`        BIGINT UNSIGNED NOT NULL COMMENT '账户 ID',
    `available_balance` BIGINT          NOT NULL DEFAULT 0 COMMENT '可用余额（分）',
    `frozen_balance`    BIGINT          NOT NULL DEFAULT 0 COMMENT '冻结余额（分）',
    `updated_at`        DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`account_id`),
    CONSTRAINT `chk_available_balance` CHECK (`available_balance` >= 0),
    CONSTRAINT `chk_frozen_balance` CHECK (`frozen_balance` >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '账户余额';

CREATE TABLE IF NOT EXISTS `voucher` (
    `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `voucher_no`   VARCHAR(32)     NOT NULL COMMENT '凭证号',
    `biz_type`     TINYINT         NOT NULL COMMENT '业务类型：1 充值 2 消费支付 3 结算',
    `biz_no`       VARCHAR(64)     NOT NULL COMMENT '业务单号',
    `status`       TINYINT         NOT NULL DEFAULT 1 COMMENT '状态：1 已入账',
    `voucher_time` DATETIME(3)     NOT NULL COMMENT '凭证时间',
    `created_at`   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_voucher_no` (`voucher_no`),
    UNIQUE KEY `uk_biz` (`biz_type`, `biz_no`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '凭证';

CREATE TABLE IF NOT EXISTS `entry` (
    `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `voucher_id` BIGINT UNSIGNED NOT NULL COMMENT '凭证 ID',
    `account_id` BIGINT UNSIGNED NOT NULL COMMENT '账户 ID',
    `direction`  TINYINT         NOT NULL COMMENT '借贷方向：1 借 2 贷',
    `amount`     BIGINT          NOT NULL COMMENT '金额（分）',
    `currency`   CHAR(3)         NOT NULL DEFAULT 'CNY' COMMENT '币种',
    `created_at` DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_voucher_id` (`voucher_id`),
    KEY `idx_account_id` (`account_id`, `created_at`),
    CONSTRAINT `chk_entry_amount` CHECK (`amount` > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '分录';

-- ============================================================
-- 支撑表
-- ============================================================

CREATE TABLE IF NOT EXISTS `idempotent_record` (
    `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `biz_type`   TINYINT         NOT NULL COMMENT '业务类型：与 voucher.biz_type 一致',
    `biz_no`     VARCHAR(64)     NOT NULL COMMENT '业务单号',
    `status`     TINYINT         NOT NULL DEFAULT 1 COMMENT '状态：1 处理中 2 成功 3 失败',
    `created_at` DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_biz` (`biz_type`, `biz_no`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '幂等记录';

CREATE TABLE IF NOT EXISTS `recharge_order` (
    `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `recharge_no`  VARCHAR(32)     NOT NULL COMMENT '充值单号',
    `user_id`      BIGINT UNSIGNED NOT NULL COMMENT '用户 ID',
    `account_id`   BIGINT UNSIGNED NOT NULL COMMENT '入账账户 ID',
    `amount`       BIGINT          NOT NULL COMMENT '充值金额（分）',
    `currency`     CHAR(3)         NOT NULL DEFAULT 'CNY' COMMENT '币种',
    `status`       TINYINT         NOT NULL DEFAULT 1 COMMENT '状态：1 处理中 2 成功 3 失败',
    `voucher_id`   BIGINT UNSIGNED NULL COMMENT '凭证 ID',
    `completed_at` DATETIME(3)     NULL COMMENT '完成时间',
    `created_at`   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_recharge_no` (`recharge_no`),
    KEY `idx_user_id` (`user_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '充值单';

CREATE TABLE IF NOT EXISTS `pay_order` (
    `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `pay_no`        VARCHAR(32)     NOT NULL COMMENT '支付单号',
    `user_id`       BIGINT UNSIGNED NOT NULL COMMENT '用户 ID',
    `merchant_id`   BIGINT UNSIGNED NOT NULL COMMENT '商户 ID',
    `amount`        BIGINT          NOT NULL COMMENT '支付金额（分）',
    `fee_amount`    BIGINT          NOT NULL DEFAULT 0 COMMENT '平台手续费（分）',
    `currency`      CHAR(3)         NOT NULL DEFAULT 'CNY' COMMENT '币种',
    `status`        TINYINT         NOT NULL DEFAULT 1 COMMENT '状态：1 处理中 2 成功 3 失败',
    `voucher_id`    BIGINT UNSIGNED NULL COMMENT '凭证 ID',
    `paid_at`       DATETIME(3)     NULL COMMENT '支付完成时间',
    `created_at`    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_pay_no` (`pay_no`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_merchant_id` (`merchant_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '支付单';

CREATE TABLE IF NOT EXISTS `fee_rule` (
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `merchant_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '商户 ID，0 表示默认规则',
    `fee_rate`    DECIMAL(8, 6)   NOT NULL DEFAULT 0 COMMENT '手续费率（如 0.006000 表示 0.6%）',
    `status`      TINYINT         NOT NULL DEFAULT 1 COMMENT '状态：1 生效 0 停用',
    `created_at`  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_merchant_id` (`merchant_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '手续费规则';

CREATE TABLE IF NOT EXISTS `settle_batch` (
    `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `batch_no`     VARCHAR(32)     NOT NULL COMMENT '结算批次号',
    `settle_date`  DATE            NOT NULL COMMENT '结算日期（T+1 的 T 日）',
    `status`       TINYINT         NOT NULL DEFAULT 1 COMMENT '状态：1 待结算 2 结算中 3 已完成 4 失败',
    `total_count`  INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT '结算笔数',
    `total_amount` BIGINT          NOT NULL DEFAULT 0 COMMENT '结算总金额（分）',
    `finished_at`  DATETIME(3)     NULL COMMENT '完成时间',
    `created_at`   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_batch_no` (`batch_no`),
    UNIQUE KEY `uk_settle_date` (`settle_date`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '结算批次';

CREATE TABLE IF NOT EXISTS `settle_order` (
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `batch_id`    BIGINT UNSIGNED NOT NULL COMMENT '结算批次 ID',
    `merchant_id` BIGINT UNSIGNED NOT NULL COMMENT '商户 ID',
    `settle_date` DATE            NOT NULL COMMENT '结算日期（T+1 的 T 日）',
    `amount`      BIGINT          NOT NULL COMMENT '结算金额（分）',
    `currency`    CHAR(3)         NOT NULL DEFAULT 'CNY' COMMENT '币种',
    `status`      TINYINT         NOT NULL DEFAULT 1 COMMENT '状态：1 待结算 2 成功 3 失败',
    `voucher_id`  BIGINT UNSIGNED NULL COMMENT '凭证 ID',
    `created_at`  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_batch_merchant` (`batch_id`, `merchant_id`),
    KEY `idx_merchant_id` (`merchant_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '结算明细';

CREATE TABLE IF NOT EXISTS `reconciliation_diff` (
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `recon_date`  DATE            NOT NULL COMMENT '对账日期',
    `biz_type`    TINYINT         NULL COMMENT '业务类型',
    `biz_no`      VARCHAR(64)     NULL COMMENT '业务单号',
    `diff_type`   TINYINT         NOT NULL COMMENT '差异类型：1 账本不平 2 业务无凭证 3 凭证无业务 4 余额不一致 5 其他',
    `diff_amount` BIGINT          NOT NULL DEFAULT 0 COMMENT '差异金额（分）',
    `description` VARCHAR(255)    NOT NULL DEFAULT '' COMMENT '差异说明',
    `status`      TINYINT         NOT NULL DEFAULT 1 COMMENT '状态：1 待处理 2 已处理 3 已忽略',
    `created_at`  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_recon_date` (`recon_date`, `status`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '对账差异';
