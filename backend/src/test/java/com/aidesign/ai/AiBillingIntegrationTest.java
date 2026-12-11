package com.aidesign.ai;

import com.aidesign.ai.dto.TextCreativeRequest;
import com.aidesign.ai.dto.TextCreativeResponse;
import com.aidesign.common.exception.DomainException;
import com.aidesign.support.IntegrationTestSupport;
import com.aidesign.user.User;
import com.aidesign.user.UserRepository;
import com.aidesign.work.TextCategory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiBillingIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private AiTextCreativeService aiTextCreativeService;

    @Autowired
    private AiCallLogRepository aiCallLogRepository;

    @Autowired
    private UserRepository users;

    @MockBean
    private AiTextClient aiTextClient;

    @Test
    void successfulGenerationDeductsOneCreditAndWritesSuccessAuditLog() {
        User user = createUser("billing_success", 20);
        when(aiTextClient.generateCreativeText(eq(TextCategory.STORY), anyList(), any()))
                .thenReturn("在霓虹与星光交织的城市里，故事开始了。");

        TextCreativeResponse response = aiTextCreativeService.generate(
                user.getId(),
                new TextCreativeRequest(TextCategory.STORY, List.of("星空", "城市"), null));

        assertThat(response.remainingCredits()).isEqualTo(19);
        assertThat(users.findById(user.getId()).orElseThrow().getCredits()).isEqualTo(19);

        List<AiCallLog> logs = aiCallLogRepository.findAll();
        assertThat(logs).hasSize(1);
        assertThat(logs.get(0).getCapability()).isEqualTo(AiCapability.TEXT_CREATIVE);
        assertThat(logs.get(0).getStatus()).isEqualTo(AiCallStatus.SUCCESS);
        assertThat(logs.get(0).getCreditsCharged()).isEqualTo(1);
        assertThat(logs.get(0).getErrorSummary()).isNull();
    }

    @Test
    void failedGenerationRefundsCreditsAndWritesFailedAuditLog() {
        User user = createUser("billing_failure", 20);
        when(aiTextClient.generateCreativeText(eq(TextCategory.COPYWRITING), anyList(), any()))
                .thenThrow(new IllegalStateException("upstream timeout"));

        assertThatThrownBy(() -> aiTextCreativeService.generate(
                user.getId(),
                new TextCreativeRequest(TextCategory.COPYWRITING, List.of("咖啡"), null)))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("upstream timeout");

        assertThat(users.findById(user.getId()).orElseThrow().getCredits()).isEqualTo(20);

        List<AiCallLog> logs = aiCallLogRepository.findAll();
        assertThat(logs).hasSize(1);
        assertThat(logs.get(0).getStatus()).isEqualTo(AiCallStatus.FAILED);
        assertThat(logs.get(0).getCreditsCharged()).isZero();
        assertThat(logs.get(0).getErrorSummary()).contains("upstream timeout");
    }

    @Test
    void insufficientCreditsBlocksTheAiCallBeforeDeduction() {
        User user = createUser("billing_broke", 0);

        assertThatThrownBy(() -> aiTextCreativeService.generate(
                user.getId(),
                new TextCreativeRequest(TextCategory.STORY, List.of("旅行"), null)))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Insufficient credits");

        verify(aiTextClient, never()).generateCreativeText(any(), anyList(), any());
        assertThat(aiCallLogRepository.findAll()).isEmpty();
        assertThat(users.findById(user.getId()).orElseThrow().getCredits()).isZero();
    }
}
