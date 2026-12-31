package com.dayixia.server.config;

import com.dayixia.common.i18n.MessageHelper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * JSON 请求体 Content-Length 应用层拦截测试。
 */
class JsonRequestSizeFilterTest {

    private final MessageHelper messageHelper = mock(MessageHelper.class);
    private final JsonRequestSizeFilter filter = new JsonRequestSizeFilter(
            messageHelper, JsonMapper.builder().build());

    @Test
    void rejectsKnownLengthJsonBodyOverLimitWithoutInvokingChain() throws Exception {
        when(messageHelper.get(com.dayixia.common.ErrorCode.MSG_CONTENT_TOO_LONG)).thenReturn("too long");
        MockHttpServletRequest request = jsonRequest((int) JsonRequestSizeFilter.MAX_JSON_BODY_BYTES + 1);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean();
        FilterChain chain = (req, res) -> invoked.set(true);

        filter.doFilter(request, response, chain);

        assertThat(invoked).isFalse();
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentAsString()).contains("\"code\":40015");
    }

    @Test
    void passesJsonBodyAtLimit() throws Exception {
        MockHttpServletRequest request = jsonRequest((int) JsonRequestSizeFilter.MAX_JSON_BODY_BYTES);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean();
        FilterChain chain = (req, res) -> invoked.set(true);

        filter.doFilter(request, response, chain);

        assertThat(invoked).isTrue();
    }

    @Test
    void passesNonJsonOversizedBody() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/projects/1/zip");
        request.setContentType(MediaType.MULTIPART_FORM_DATA_VALUE);
        request.setContent(new byte[(int) JsonRequestSizeFilter.MAX_JSON_BODY_BYTES + 1]);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean();
        FilterChain chain = (req, res) -> invoked.set(true);

        filter.doFilter(request, response, chain);

        assertThat(invoked).isTrue();
    }

    @Test
    void passesUnknownLengthJsonBodyForParserLimits() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/projects/1/sessions/2/messages");
        request.setContentType(MediaType.APPLICATION_JSON_VALUE);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean();
        FilterChain chain = (req, res) -> invoked.set(true);

        filter.doFilter(request, response, chain);

        assertThat(invoked).isTrue();
    }

    private static MockHttpServletRequest jsonRequest(int bodyBytes) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/projects/1/sessions/2/messages");
        request.setContentType(MediaType.APPLICATION_JSON_VALUE);
        request.setContent("a".repeat(bodyBytes).getBytes(StandardCharsets.UTF_8));
        return request;
    }
}
