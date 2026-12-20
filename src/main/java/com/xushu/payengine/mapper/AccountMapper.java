package com.xushu.payengine.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xushu.payengine.schema.Account;

public interface AccountMapper extends BaseMapper<Account> {

    default Account selectByOwnerTypeAndOwnerIdAndAccountType(Integer ownerType, Long ownerId, Integer accountType) {
        return selectOne(new LambdaQueryWrapper<Account>()
                .eq(Account::getOwnerType, ownerType)
                .eq(Account::getOwnerId, ownerId)
                .eq(Account::getAccountType, accountType));
    }
}
