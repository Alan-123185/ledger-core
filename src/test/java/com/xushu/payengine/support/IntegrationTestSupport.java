package com.xushu.payengine.support;

import com.xushu.payengine.common.Direction;
import com.xushu.payengine.dto.EntryParam;
import com.xushu.payengine.dto.MerchantRegisterRequest;
import com.xushu.payengine.dto.MerchantRegisterResponse;
import com.xushu.payengine.dto.RegisterRequest;
import com.xushu.payengine.dto.RegisterResponse;
import com.xushu.payengine.service.MerchantService;
import com.xushu.payengine.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

/**
 * 集成测试基类：使用独立的测试库 pay_engine_test，每个用例前清空业务数据并重新初始化内部账户。
 */
@SpringBootTest
@ActiveProfiles("test")
public abstract class IntegrationTestSupport {

    private static final String[] TABLES_TO_TRUNCATE = {
            "entry", "voucher", "idempotent_record", "recharge_order", "pay_order",
            "account_balance", "account", "user", "merchant", "fee_rule",
            "settle_batch", "settle_order", "reconciliation_diff"
    };

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected UserService userService;

    @Autowired
    protected MerchantService merchantService;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    protected void resetDatabase() throws SQLException {
        for (String table : TABLES_TO_TRUNCATE) {
            jdbcTemplate.execute("TRUNCATE TABLE `" + table + "`");
        }
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new FileSystemResource("sql/init_data.sql"));
        }
    }

    protected RegisterResponse registerUser(String userName) {
        RegisterRequest request = new RegisterRequest();
        request.setUserName(userName);
        return userService.register(request);
    }

    protected MerchantRegisterResponse registerMerchant(String merchantName) {
        MerchantRegisterRequest request = new MerchantRegisterRequest();
        request.setMerchantName(merchantName);
        return merchantService.register(request);
    }

    protected EntryParam entryParam(Long accountId, Direction direction, long amount) {
        EntryParam entry = new EntryParam();
        entry.setAccountId(accountId);
        entry.setDirection(direction.getCode());
        entry.setAmount(amount);
        return entry;
    }

    protected Long accountId(String accountNo) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM account WHERE account_no = ?", Long.class, accountNo);
    }

    protected long availableBalance(String accountNo) {
        Long balance = jdbcTemplate.queryForObject(
                "SELECT b.available_balance FROM account_balance b JOIN account a ON a.id = b.account_id WHERE a.account_no = ?",
                Long.class, accountNo);
        return balance == null ? 0L : balance;
    }

    protected int count(String table) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM `" + table + "`", Integer.class);
        return count == null ? 0 : count;
    }
}
