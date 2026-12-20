-- Pay-Engine 初始化数据（MySQL 8.0+）
-- 需在 schema.sql 执行之后运行
-- 约定：内部账户 owner_type = 3、owner_id = 0
--   备付金：asset 性质，余额方向 借（1）
--   手续费收入：收入性质，余额方向 贷（2）
-- 名为 A_RESERVE 的账户为备付金账户，名为 A_FEE_INCOME 的账户为手续费收入账户



SET NAMES utf8mb4;

INSERT IGNORE INTO `account` (`account_no`, `owner_type`, `owner_id`, `account_type`, `direction`, `status`)
VALUES
    ('A_RESERVE', 3, 0, 4, 1, 1),
    ('A_FEE_INCOME', 3, 0, 5, 2, 1);

INSERT IGNORE INTO `account_balance` (`account_id`, `available_balance`, `frozen_balance`)
SELECT `id`, 0, 0
FROM `account`
WHERE `account_no` IN ('A_RESERVE', 'A_FEE_INCOME');

INSERT IGNORE INTO `fee_rule` (`merchant_id`, `fee_rate`, `status`)
VALUES (0, 0.006000, 1);
