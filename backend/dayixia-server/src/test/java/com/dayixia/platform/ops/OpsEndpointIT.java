package com.dayixia.platform.ops;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

import com.dayixia.platform.support.IntegrationTestBase;

/**
 * 运维端点与匿名路径口径：探活匿名可用、信息需登录、文件路径只放行头像目录。
 */
class OpsEndpointIT extends IntegrationTestBase {

    @Test
    void healthIsAnonymousAndUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void readinessProbeIsAnonymous() throws Exception {
        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void infoRequiresLogin() throws Exception {
        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40101));
    }

    @Test
    void nonAvatarFilePathRequiresLogin() throws Exception {
        mockMvc.perform(get("/api/files/others/report.png"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40101));
    }

    @Test
    void avatarPathIsAnonymous() throws Exception {
        // 匿名可进入控制器；文件不存在是业务结果，不是鉴权拦截
        mockMvc.perform(get("/api/files/avatars/1001.png"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40402));
    }
}
