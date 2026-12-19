package com.xushu.payengine.service.impl;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.xushu.payengine.common.ErrorCode;
import com.xushu.payengine.dto.MerchantRegisterRequest;
import com.xushu.payengine.dto.MerchantRegisterResponse;
import com.xushu.payengine.exception.BusinessException;
import com.xushu.payengine.mapper.AccountBalanceMapper;
import com.xushu.payengine.mapper.AccountMapper;
import com.xushu.payengine.mapper.MerchantMapper;
import com.xushu.payengine.schema.Account;
import com.xushu.payengine.schema.AccountBalance;
import com.xushu.payengine.schema.Merchant;
import com.xushu.payengine.service.MerchantService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MerchantServiceImpl implements MerchantService {

    private static final int MERCHANT_NAME_MAX_LENGTH = 64;
    private static final int OWNER_TYPE_MERCHANT = 2;
    private static final int ACCOUNT_TYPE_MERCHANT_AVAILABLE = 2;
    private static final int ACCOUNT_TYPE_MERCHANT_PENDING = 3;
    private static final int DIRECTION_CREDIT = 2;
    private static final int STATUS_NORMAL = 1;
    private static final String CURRENCY_CNY = "CNY";

    private final MerchantMapper merchantMapper;
    private final AccountMapper accountMapper;
    private final AccountBalanceMapper accountBalanceMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MerchantRegisterResponse register(MerchantRegisterRequest request) {
        String merchantName = request.getMerchantName() == null ? "" : request.getMerchantName().trim();
        if (merchantName.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "商户名称不能为空");
        }
        if (merchantName.length() > MERCHANT_NAME_MAX_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "商户名称长度不能超过" + MERCHANT_NAME_MAX_LENGTH);
        }
        //先插入商户表
        Merchant merchant = new Merchant();
        merchant.setMerchantNo("M" + IdWorker.getIdStr());
        merchant.setMerchantName(merchantName);
        merchant.setStatus(STATUS_NORMAL);
        merchantMapper.insert(merchant);

        //商户可用和商户待结算不一样 插入两个账户
        Account availableAccount = createAccount(merchant.getId(), ACCOUNT_TYPE_MERCHANT_AVAILABLE);
        Account pendingAccount = createAccount(merchant.getId(), ACCOUNT_TYPE_MERCHANT_PENDING);

        return new MerchantRegisterResponse(
                merchant.getId(),
                merchant.getMerchantNo(),
                availableAccount.getAccountNo(),
                pendingAccount.getAccountNo());
    }

    private Account createAccount(Long merchantId, int accountType) {
        Account account = new Account();
        account.setAccountNo("A" + IdWorker.getIdStr());
        account.setOwnerType(OWNER_TYPE_MERCHANT);
        account.setOwnerId(merchantId);
        account.setAccountType(accountType);
        account.setDirection(DIRECTION_CREDIT);
        account.setCurrency(CURRENCY_CNY);
        account.setStatus(STATUS_NORMAL);
        accountMapper.insert(account);

        AccountBalance balance = new AccountBalance();
        balance.setAccountId(account.getId());
        balance.setAvailableBalance(0L);
        balance.setFrozenBalance(0L);
        accountBalanceMapper.insert(balance);

        return account;
    }
}
