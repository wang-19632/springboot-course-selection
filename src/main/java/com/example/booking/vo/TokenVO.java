package com.example.booking.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class TokenVO {

    /** 进门票：30 分钟，调业务接口时放在 Authorization: Bearer 里 */
    private String accessToken;

    /** 换票券：7 天，只用来调 /auth/refresh 换新 access */
    private String refreshToken;
}
