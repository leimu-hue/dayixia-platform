package com.dayixia.platform.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.FilterChain;

/**
 * 请求标识过滤器测试：生成与沿用规则、响应头回传、上下文清理。
 */
class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    private static MockHttpServletRequest requestWithoutId() {
        return new MockHttpServletRequest("GET", "/api/user/profile");
    }

    @Test
    void doFilter_noClientId_generatesIdAndEchoesInResponseHeader() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> insideChain = new AtomicReference<>();

        filter.doFilter(requestWithoutId(), response, recordMdc(insideChain));

        String header = response.getHeader(RequestIdFilter.HEADER_NAME);
        assertThat(header).hasSize(32);
        assertThat(insideChain.get()).isEqualTo(header);
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void doFilter_validClientId_reusesItAsIs() throws Exception {
        MockHttpServletRequest request = requestWithoutId();
        request.addHeader(RequestIdFilter.HEADER_NAME, "3f2a9c1e8b7d4a05");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> insideChain = new AtomicReference<>();

        filter.doFilter(request, response, recordMdc(insideChain));

        assertThat(response.getHeader(RequestIdFilter.HEADER_NAME)).isEqualTo("3f2a9c1e8b7d4a05");
        assertThat(insideChain.get()).isEqualTo("3f2a9c1e8b7d4a05");
    }

    @Test
    void doFilter_illegalClientId_regeneratesWithoutFailing() throws Exception {
        MockHttpServletRequest request = requestWithoutId();
        request.addHeader(RequestIdFilter.HEADER_NAME, "short");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, recordMdc(new AtomicReference<>()));

        assertThat(response.getHeader(RequestIdFilter.HEADER_NAME)).hasSize(32);
    }

    @Test
    void doFilter_chainFails_stillClearsMdc() {
        MockHttpServletRequest request = requestWithoutId();
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain failing = (req, res) -> {
            throw new IllegalStateException("boom");
        };

        Throwable thrown = catchThrowable(() -> filter.doFilter(request, response, failing));

        assertThat(thrown).isInstanceOf(IllegalStateException.class);
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }

    private static FilterChain recordMdc(AtomicReference<String> holder) {
        return (req, res) -> holder.set(MDC.get(RequestIdFilter.MDC_KEY));
    }
}
