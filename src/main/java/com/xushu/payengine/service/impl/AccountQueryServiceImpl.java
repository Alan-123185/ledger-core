package com.xushu.payengine.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xushu.payengine.common.ErrorCode;
import com.xushu.payengine.dto.BalanceResponse;
import com.xushu.payengine.dto.EntryQueryResponse;
import com.xushu.payengine.dto.PageResponse;
import com.xushu.payengine.exception.BusinessException;
import com.xushu.payengine.mapper.AccountBalanceMapper;
import com.xushu.payengine.mapper.AccountMapper;
import com.xushu.payengine.mapper.EntryMapper;
import com.xushu.payengine.mapper.VoucherMapper;
import com.xushu.payengine.schema.Account;
import com.xushu.payengine.schema.AccountBalance;
import com.xushu.payengine.schema.Entry;
import com.xushu.payengine.schema.Voucher;
import com.xushu.payengine.service.AccountQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AccountQueryServiceImpl implements AccountQueryService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private final AccountMapper accountMapper;
    private final AccountBalanceMapper accountBalanceMapper;
    private final EntryMapper entryMapper;
    private final VoucherMapper voucherMapper;

    @Override
    public BalanceResponse getBalance(String accountNo) {
        Account account = getAccountByNo(accountNo);
        AccountBalance balance = accountBalanceMapper.selectById(account.getId());
        if (balance == null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "账户余额记录不存在");
        }
        return new BalanceResponse(account.getAccountNo(), balance.getAvailableBalance(), balance.getFrozenBalance());
    }

    @Override
    public PageResponse<EntryQueryResponse> listEntries(String accountNo, int page, int size) {
        Account account = getAccountByNo(accountNo);

        int currentPage = Math.max(1,page);
        int pageSize = size < 1 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        long offset = (long) (currentPage - 1) * pageSize;

        long total = entryMapper.selectCount(
                new LambdaQueryWrapper<Entry>().eq(Entry::getAccountId, account.getId()));
        if (total == 0) {
            return new PageResponse<>(0L, List.of());
        }

        List<Entry> entries = entryMapper.selectList(
                new LambdaQueryWrapper<Entry>()
                        .eq(Entry::getAccountId, account.getId())
                        .orderByDesc(Entry::getId)
                        .last("LIMIT " + offset + ", " + pageSize));
        if (entries.isEmpty()) {
            return new PageResponse<>(total, List.of());
        }

        Set<Long> voucherIds = entries.stream().map(Entry::getVoucherId).collect(Collectors.toSet());
        Map<Long, Voucher> voucherMap = voucherMapper.selectBatchIds(voucherIds).stream()
                .collect(Collectors.toMap(Voucher::getId, Function.identity()));

        List<EntryQueryResponse> records = new ArrayList<>(entries.size());
        for (Entry entry : entries) {
            Voucher voucher = voucherMap.get(entry.getVoucherId());
            records.add(new EntryQueryResponse(
                    entry.getId(),
                    voucher == null ? null : voucher.getVoucherNo(),
                    entry.getDirection(),
                    entry.getAmount(),
                    entry.getCreatedAt()));
        }
        return new PageResponse<>(total, records);
    }

    private Account getAccountByNo(String accountNo) {
        if (accountNo == null || accountNo.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "账户号不能为空");
        }
        Account account = accountMapper.selectOne(
                new LambdaQueryWrapper<Account>().eq(Account::getAccountNo, accountNo));
        if (account == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "账户不存在");
        }
        return account;
    }
}
