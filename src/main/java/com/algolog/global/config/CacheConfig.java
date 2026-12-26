// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.global.config;

import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

    // 캐시(Redis)가 응답하지 않아도 요청은 실패하지 않는다. 오류를 기록하고 DB 에서 읽은 값으로 응답한다.
    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }
}
