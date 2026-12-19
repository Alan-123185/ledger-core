package com.xushu.payengine.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xushu.payengine.schema.AccountBalance;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface AccountBalanceMapper extends BaseMapper<AccountBalance> {

    @Update("UPDATE account_balance SET available_balance = available_balance + #{amount} WHERE account_id = #{accountId}")
    int increaseAvailableBalance(@Param("accountId") Long accountId, @Param("amount") Long amount);

    @Update("UPDATE account_balance SET available_balance = available_balance - #{amount} WHERE account_id = #{accountId} AND available_balance >= #{amount}")
    int decreaseAvailableBalance(@Param("accountId") Long accountId, @Param("amount") Long amount);
}
