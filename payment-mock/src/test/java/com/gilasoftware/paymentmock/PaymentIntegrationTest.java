package com.gilasoftware.paymentmock;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "payment.mode=DECLINED")
@AutoConfigureMockMvc
class PaymentIntegrationTest {

    @Autowired MockMvc http;

    @Test
    void storesTheDefinitiveResultAndReplaysTheOriginalAmount() throws Exception {
        var initial = http.perform(post("/api/v1/payments").contentType(APPLICATION_JSON)
                        .header("Idempotency-Key", "71").content("""
                                {"orderId":71,"amount":29.99}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DECLINED"))
                .andExpect(jsonPath("$.amount").value(29.99)).andReturn();
        var replay = http.perform(post("/api/v1/payments").contentType(APPLICATION_JSON)
                        .header("Idempotency-Key", "71").content("""
                                {"orderId":71,"amount":50.00}
                                """))
                .andExpect(status().isOk()).andReturn();
        assertThat(replay.getResponse().getContentAsString()).isEqualTo(initial.getResponse().getContentAsString());
    }

    @Test
    void rejectsInvalidAmountAndMismatchedKey() throws Exception {
        http.perform(post("/api/v1/payments").contentType(APPLICATION_JSON).header("Idempotency-Key", "71")
                        .content("""
                                {"orderId":71,"amount":29.999}
                                """))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.instance").value("/api/v1/payments"))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        http.perform(post("/api/v1/payments").contentType(APPLICATION_JSON).header("Idempotency-Key", "72")
                        .content("""
                                {"orderId":71,"amount":29.99}
                                """))
                .andExpect(status().isBadRequest());
    }
}
