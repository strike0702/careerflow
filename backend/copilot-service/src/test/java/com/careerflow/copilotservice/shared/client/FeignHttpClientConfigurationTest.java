package com.careerflow.copilotservice.shared.client;

import com.careerflow.copilotservice.AbstractIntegrationTest;
import feign.Client;
import feign.hc5.ApacheHttp5Client;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class FeignHttpClientConfigurationTest extends AbstractIntegrationTest {

    @Autowired
    private Client feignClient;

    @Test
    void usesApacheHttpClient5ForFeignCalls() {
        assertThat(feignClient).isInstanceOf(ApacheHttp5Client.class);
    }
}
