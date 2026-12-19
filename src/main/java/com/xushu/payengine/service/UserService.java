package com.xushu.payengine.service;

import com.xushu.payengine.dto.RegisterRequest;
import com.xushu.payengine.dto.RegisterResponse;

public interface UserService {
    RegisterResponse register(RegisterRequest request);
}
