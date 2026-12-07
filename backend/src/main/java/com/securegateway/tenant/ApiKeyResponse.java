package com.securegateway.tenant;

public class ApiKeyResponse {

    private String keyPrefix;
    private String apiKey; // only populated once at creation time
    private String name;
    private ApiKey.KeyStatus status;

    public ApiKeyResponse() {
    }

    public ApiKeyResponse(String keyPrefix, String apiKey, String name, ApiKey.KeyStatus status) {
        this.keyPrefix = keyPrefix;
        this.apiKey = apiKey;
        this.name = name;
        this.status = status;
    }

    public String getKeyPrefix() {
        return keyPrefix;
    }

    public void setKeyPrefix(String keyPrefix) {
        this.keyPrefix = keyPrefix;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public ApiKey.KeyStatus getStatus() {
        return status;
    }

    public void setStatus(ApiKey.KeyStatus status) {
        this.status = status;
    }
}
