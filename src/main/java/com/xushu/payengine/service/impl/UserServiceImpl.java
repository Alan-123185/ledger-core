package com.xushu.payengine.service.impl;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.xushu.payengine.common.ErrorCode;
import com.xushu.payengine.dto.RegisterRequest;
import com.xushu.payengine.dto.RegisterResponse;
import com.xushu.payengine.exception.BusinessException;
import com.xushu.payengine.mapper.AccountBalanceMapper;
import com.xushu.payengine.mapper.AccountMapper;
import com.xushu.payengine.mapper.UserMapper;
import com.xushu.payengine.schema.Account;
import com.xushu.payengine.schema.AccountBalance;
import com.xushu.payengine.schema.User;
import com.xushu.payengine.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private static final int USER_NAME_MAX_LENGTH = 64;
    private static final int OWNER_TYPE_USER = 1;
    private static final int ACCOUNT_TYPE_USER_BALANCE = 1;
    private static final int DIRECTION_CREDIT = 2;
    private static final int STATUS_NORMAL = 1;
    private static final String CURRENCY_CNY = "CNY";

    private final UserMapper userMapper;
    private final AccountMapper accountMapper;
    private final AccountBalanceMapper accountBalanceMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RegisterResponse register(RegisterRequest request) {
        String userName = request.getUserName() == null ? "" : request.getUserName().trim();
        if (userName.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "用户名不能为空");
        }
        if (userName.length() > USER_NAME_MAX_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "用户名长度不能超过" + USER_NAME_MAX_LENGTH);
        }

        User user = new User();
        user.setUserNo("U" + IdWorker.getIdStr());
        user.setUserName(userName);
        user.setStatus(STATUS_NORMAL);
        userMapper.insert(user);

        Account account = new Account();
        account.setAccountNo("A" + IdWorker.getIdStr());
        account.setOwnerType(OWNER_TYPE_USER);
        account.setOwnerId(user.getId());
        account.setAccountType(ACCOUNT_TYPE_USER_BALANCE);
        account.setDirection(DIRECTION_CREDIT);
        account.setCurrency(CURRENCY_CNY);
        account.setStatus(STATUS_NORMAL);
        accountMapper.insert(account);

        AccountBalance balance = new AccountBalance();
        balance.setAccountId(account.getId());
        balance.setAvailableBalance(0L);
        balance.setFrozenBalance(0L);
        accountBalanceMapper.insert(balance);

        return new RegisterResponse(user.getId(), user.getUserNo(), account.getAccountNo());
    }
}
