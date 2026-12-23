package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * One question asked to the AI assistant. Written only by AiService.
 */
@Entity
@Table(name = "ai_chat_log")
public class AiChatLog extends TenantEntity {

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "client_id")
    private Long clientId;

    @Column(name = "campaign_id")
    private Long campaignId;

    @Column(name = "question", nullable = false, length = 500)
    private String question;

    @Column(name = "answer_length", nullable = false)
    private int answerLength;

    @Column(name = "mode", nullable = false, length = 10)
    private String mode;

    public AiChatLog() {
    }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getCampaignId() { return campaignId; }
    public void setCampaignId(Long campaignId) { this.campaignId = campaignId; }

    public String getQuestion() { return question; }
    public void setQuestion(String question) { this.question = question; }

    public int getAnswerLength() { return answerLength; }
    public void setAnswerLength(int answerLength) { this.answerLength = answerLength; }

    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
}