package com.securegateway.tenant;

public class TenantResponse {

    private String tenantId;
    private String name;
    private String contactEmail;
    private Tenant.Status status;
    private Integer rateLimitRps;
    private Integer rateLimitWindowSeconds;

    public TenantResponse() {
    }

    public TenantResponse(Tenant tenant) {
        this.tenantId = tenant.getTenantId();
        this.name = tenant.getName();
        this.contactEmail = tenant.getContactEmail();
        this.status = tenant.getStatus();
        this.rateLimitRps = tenant.getRateLimitRps();
        this.rateLimitWindowSeconds = tenant.getRateLimitWindowSeconds();
    }

    public String getTenantId() {
        return tenantId;
    }

    public void setTenantId(String tenantId) {
        this.tenantId = tenantId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public void setContactEmail(String contactEmail) {
        this.contactEmail = contactEmail;
    }

    public Tenant.Status getStatus() {
        return status;
    }

    public void setStatus(Tenant.Status status) {
        this.status = status;
    }

    public Integer getRateLimitRps() {
        return rateLimitRps;
    }

    public void setRateLimitRps(Integer rateLimitRps) {
        this.rateLimitRps = rateLimitRps;
    }

    public Integer getRateLimitWindowSeconds() {
        return rateLimitWindowSeconds;
    }

    public void setRateLimitWindowSeconds(Integer rateLimitWindowSeconds) {
        this.rateLimitWindowSeconds = rateLimitWindowSeconds;
    }
}
