// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.global.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

// 상태 확인 주소와 지표 주소가 열려 있고, 대시보드와 경보가 읽는 지표가 실제로 나오는지 확인한다.
// 시험에서는 지표 내보내기가 기본으로 꺼지므로 Prometheus 형식만 켠다.
@SpringBootTest(properties = "management.prometheus.metrics.export.enabled=true")
@AutoConfigureMockMvc
class MetricsEndpointTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("상태 확인 주소는 로그인 없이 열리고 상태 한 줄만 알려 준다")
    void healthIsPublicAndBrief() throws Exception {
        mockMvc.perform(get("/healthz"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"))
            .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    @DisplayName("응답 시간 구간과 DB 연결 수가 Prometheus 형식으로 나온다")
    void metricsAreExported() throws Exception {
        // 요청을 한 번 보내 응답 시간 지표를 만든다
        mockMvc.perform(get("/api/problems")).andExpect(status().isOk());

        String metrics = mockMvc.perform(get("/actuator/prometheus"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();

        assertThat(metrics)
            .contains("http_server_requests_seconds_bucket{")
            .contains("uri=\"/api/problems\"")
            .contains("le=\"0.25\"")
            .contains("hikaricp_connections_active")
            .contains("hikaricp_connections_pending");
    }
}
