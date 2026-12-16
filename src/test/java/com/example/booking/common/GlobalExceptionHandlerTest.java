package com.example.booking.common;

import com.example.booking.dto.CourseSaveDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @RestController
    static class DummyController {
        @GetMapping("/illegal")
        public Result<Void> illegal() {
            throw new IllegalArgumentException("课程不存在或者未发布");
        }

        @GetMapping("/forbidden")
        public Result<Void> forbidden() {
            throw new ForbiddenException("无权操作该课程");
        }

        @GetMapping("/too-many")
        public Result<Void> tooMany() {
            throw new TooManyRequestsException("操作太频繁，请稍后再试");
        }

        @GetMapping("/boom")
        public Result<Void> boom() {
            throw new RuntimeException("db password=123456 leaked");
        }

        @GetMapping("/need")
        public Result<Void> need(@RequestParam String x) {
            return Result.ok(null);
        }

        @GetMapping("/items/{id}")
        public Result<Long> item(@PathVariable Long id) {
            return Result.ok(id);
        }

        @PostMapping("/body")
        public Result<Void> body(@RequestBody Map<String, Object> body) {
            return Result.ok(null);
        }

        @PostMapping("/course")
        public Result<Void> course(@RequestBody @Valid CourseSaveDTO dto) {
            return Result.ok(null);
        }
    }

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new DummyController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("业务参数错误 → 400 且回传 message")
    void illegalArgument_400() throws Exception {
        mockMvc.perform(get("/illegal"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("课程不存在或者未发布"));
    }

    @Test
    @DisplayName("越权 → 403")
    void forbidden_403() throws Exception {
        mockMvc.perform(get("/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").value("无权操作该课程"));
    }

    @Test
    @DisplayName("限流 → 429")
    void tooManyRequests_429() throws Exception {
        mockMvc.perform(get("/too-many"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(429));
    }

    @Test
    @DisplayName("未知异常 → 500，只返回固定文案，不泄露内部细节")
    void unexpected_500WithoutLeakingDetail() throws Exception {
        String body = mockMvc.perform(get("/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.message").value("系统繁忙，请稍后重试"))
                .andReturn().getResponse().getContentAsString();
        assertFalse(body.contains("password"));
        assertFalse(body.contains("123456"));
    }

    @Test
    @DisplayName("缺少必填请求参数 → 400 并指出参数名")
    void missingParam_400() throws Exception {
        mockMvc.perform(get("/need"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("缺少参数: x"));
    }

    @Test
    @DisplayName("路径参数类型不匹配 → 400，不会被兜底吞成 500")
    void typeMismatch_400() throws Exception {
        mockMvc.perform(get("/items/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("参数类型错误: id"));
    }

    @Test
    @DisplayName("请求体 JSON 非法 → 400")
    void unreadableBody_400() throws Exception {
        mockMvc.perform(post("/body").contentType(MediaType.APPLICATION_JSON).content("{bad"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("请求体格式错误"));
    }

    @Test
    @DisplayName("DTO 校验失败 → 400 并返回字段错误")
    void validationFailed_400() throws Exception {
        mockMvc.perform(post("/course").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @DisplayName("重复键 → 400 统一提示")
    void duplicateKey_400() throws Exception {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        var resp = handler.duplicateKey(new org.springframework.dao.DuplicateKeyException("uk_enroll"));
        org.junit.jupiter.api.Assertions.assertEquals(400, resp.getStatusCode().value());
        org.junit.jupiter.api.Assertions.assertEquals("记录已存在，请勿重复提交", resp.getBody().getMessage());
    }
}
