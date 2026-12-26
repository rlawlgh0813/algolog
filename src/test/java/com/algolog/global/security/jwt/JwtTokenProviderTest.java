// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.global.security.jwt;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class JwtTokenProviderTest {

    @Test
    @DisplayName("JWT secret 이 비어 있거나 32바이트보다 짧으면 생성 단계에서 실패한다")
    void rejectShortSecret() {
        assertThatThrownBy(() -> new JwtTokenProvider("", 3_600_000L))
            .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtTokenProvider("too-short-secret", 3_600_000L))
            .isInstanceOf(IllegalStateException.class);
    }
}
