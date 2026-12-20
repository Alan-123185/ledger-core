package com.xushu.payengine.service;

import com.xushu.payengine.dto.BalanceResponse;
import com.xushu.payengine.dto.EntryQueryResponse;
import com.xushu.payengine.dto.PageResponse;

public interface AccountQueryService {
    BalanceResponse getBalance(String accountNo);

    PageResponse<EntryQueryResponse> listEntries(String accountNo, int page, int size);
}
