package com.xushu.payengine.service;

import com.xushu.payengine.dto.EntryParam;
import com.xushu.payengine.schema.Voucher;

import java.util.List;

public interface LedgerService {
    Voucher post(Integer bizType, String bizNo, List<EntryParam> entries);
}
