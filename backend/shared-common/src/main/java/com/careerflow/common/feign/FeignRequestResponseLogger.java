package com.careerflow.common.feign;

import com.careerflow.common.observability.CorrelationIdConstants;
import feign.Logger;
import feign.Request;
import feign.Response;
import feign.Util;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Logs Feign request and response metadata at INFO. Never logs Authorization headers or JWT bodies.
 */
public class FeignRequestResponseLogger extends Logger {

    private static final org.slf4j.Logger log = LoggerFactory.getLogger(FeignRequestResponseLogger.class);
    private static final int MAX_BODY_LENGTH = 4096;

    @Override
    protected void log(String configKey, String format, Object... args) {
        if (log.isDebugEnabled()) {
            log.debug("[{}] {}", configKey, String.format(format, args));
        }
    }

    @Override
    protected void logRequest(String configKey, Level logLevel, Request request) {
        if (!isEnabled()) {
            return;
        }

        String body = request.body() == null
            ? ""
            : truncate(new String(request.body(), request.charset() != null ? request.charset() : StandardCharsets.UTF_8));

        log.info(
            "Feign request: client={} method={} url={} requestId={} body={}",
            configKey,
            request.httpMethod(),
            request.url(),
            MDC.get(CorrelationIdConstants.MDC_KEY),
            body.isBlank() ? "<empty>" : body
        );
    }

    @Override
    protected Response logAndRebufferResponse(String configKey, Level logLevel, Response response, long elapsedTime)
        throws IOException {
        if (!isEnabled()) {
            return response;
        }

        int status = response.status();
        if (response.body() != null && status != 204 && status != 205) {
            byte[] bodyData = Util.toByteArray(response.body().asInputStream());
            String body = bodyData.length == 0
                ? "<empty>"
                : truncate(new String(bodyData, response.charset() != null ? response.charset() : StandardCharsets.UTF_8));

            log.info(
                "Feign response: client={} status={} durationMs={} requestId={} body={}",
                configKey,
                status,
                elapsedTime,
                MDC.get(CorrelationIdConstants.MDC_KEY),
                body
            );
            return response.toBuilder().body(bodyData).build();
        }

        log.info(
            "Feign response: client={} status={} durationMs={} requestId={} body=<empty>",
            configKey,
            status,
            elapsedTime,
            MDC.get(CorrelationIdConstants.MDC_KEY)
        );
        return response;
    }

    static String truncate(String value) {
        if (value == null) {
            return "";
        }
        if (value.length() <= MAX_BODY_LENGTH) {
            return value;
        }
        return value.substring(0, MAX_BODY_LENGTH) + "...[truncated]";
    }

    private static boolean isEnabled() {
        return log.isInfoEnabled();
    }
}
