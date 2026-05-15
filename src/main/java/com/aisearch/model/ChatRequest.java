package com.aisearch.model;

import jakarta.validation.constraints.NotBlank;

public class ChatRequest {

    @NotBlank(message = "消息内容不能为空")
    private String message;

    private String sessionId;

    private boolean useHybrid = true;

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public boolean isUseHybrid() {
        return useHybrid;
    }

    public void setUseHybrid(boolean useHybrid) {
        this.useHybrid = useHybrid;
    }
}
