package com.xushu.payengine.service;

//import com.xushu.payengine.dto.FreezeRequest;
import com.xushu.payengine.dto.PayRequest;
import com.xushu.payengine.dto.PayResponse;

public interface PayService {
    PayResponse pay(PayRequest request);

//    void freeze(FreezeRequest request);
//
//    void unfreeze(FreezeRequest request);
}
