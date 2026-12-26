// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.algolog.domain.solutionrecord.SolvingStatus;
import com.algolog.domain.solutionrecord.Visibility;
import com.algolog.dto.auth.LoginRequest;
import com.algolog.dto.auth.SignupRequest;
import com.algolog.dto.problem.ProblemCreateRequest;
import com.algolog.dto.solutionrecord.SolutionRecordCreateRequest;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

// 여러 시험이 같이 쓰는 API 호출. MockMvc 로 실제 요청을 보내고 응답에서 필요한 값만 꺼낸다.
public final class TestApi {

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;

    public TestApi(MockMvc mockMvc, ObjectMapper objectMapper) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
    }

    // 새 사용자를 가입 · 로그인시키고 Authorization 헤더에 넣을 값을 돌려준다.
    public String signupAndLogin(String prefix) throws Exception {
        String email = prefix + "-" + UUID.randomUUID() + "@example.com";
        String password = "password1234";
        send(post("/api/auth/signup"), null, new SignupRequest(email, password, prefix), 201);
        JsonNode login = send(post("/api/auth/login"), null, new LoginRequest(email, password), 200);
        return "Bearer " + login.get("accessToken").asText();
    }

    public long createProblem(String authorization) throws Exception {
        ProblemCreateRequest request = new ProblemCreateRequest(
            "TEST-" + UUID.randomUUID().toString().substring(0, 8), UUID.randomUUID().toString(), "시험 문제", "Gold V");
        return send(post("/api/problems"), authorization, request, 201).get("id").asLong();
    }

    public long createRecord(String authorization, long problemId, SolvingStatus solvingStatus, boolean reviewNeeded)
        throws Exception {
        SolutionRecordCreateRequest request = new SolutionRecordCreateRequest(
            problemId, "시험 풀이", "풀이 설명", null, solvingStatus, reviewNeeded, Visibility.PRIVATE);
        return send(post("/api/solution-records"), authorization, request, 201).get("id").asLong();
    }

    public JsonNode stats(long problemId) throws Exception {
        return send(get("/api/problems/{problemId}/stats", problemId), null, null, 200);
    }

    private JsonNode send(MockHttpServletRequestBuilder request, String authorization, Object body, int expectedStatus)
        throws Exception {
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        String response = mockMvc.perform(request)
            .andExpect(status().is(expectedStatus))
            .andReturn()
            .getResponse()
            .getContentAsString();
        return objectMapper.readTree(response);
    }
}
