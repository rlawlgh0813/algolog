// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.global.exception;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("JSON 형식이 깨진 요청은 400 응답을 반환한다")
    void malformedJson() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    @DisplayName("쿼리 값이 enum 에 없으면 400 응답을 반환한다")
    void invalidEnumQueryParameter() throws Exception {
        mockMvc.perform(get("/api/public/solution-records")
                .param("solvingStatus", "NOT_A_STATUS"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    @DisplayName("없는 주소는 404 응답을 반환한다")
    void unknownPath() throws Exception {
        mockMvc.perform(get("/api/no-such-path")
                .with(authentication(loggedInUser())))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    @DisplayName("지원하지 않는 HTTP 메서드는 405 응답을 반환한다")
    void unsupportedMethod() throws Exception {
        mockMvc.perform(delete("/api/problems/1")
                .with(authentication(loggedInUser())))
            .andExpect(status().isMethodNotAllowed())
            .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    private UsernamePasswordAuthenticationToken loggedInUser() {
        return new UsernamePasswordAuthenticationToken(1L, null, List.of());
    }
}
