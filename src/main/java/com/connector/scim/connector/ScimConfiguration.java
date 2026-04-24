package com.connector.scim.connector;

import org.identityconnectors.common.security.GuardedString;
import org.identityconnectors.framework.spi.AbstractConfiguration;
import org.identityconnectors.framework.spi.ConfigurationProperty;

/**
 * SCIM 2.0 Connector Configuration for AWS IAM Identity Center
 * Compatible with midPoint ICF framework
 */
public class ScimConfiguration extends AbstractConfiguration {

    // ── Core SCIM endpoint ──────────────────────────────────────────────────
    private String scimEndpoint;
    private String scimVersion = "v2";

    // ── Authentication ───────────────────────────────────────────────────────
    private String authenticationType = "BEARER_TOKEN"; // BEARER_TOKEN | OAUTH2 | BASIC
    private GuardedString bearerToken;

    // OAuth2 fields (optional - for future use)
    private String clientId;
    private GuardedString clientSecret;
    private String loginUrl;
    private String grantType = "client_credentials";

    // Basic Auth fields (optional)
    private String username;
    private GuardedString password;

    // ── Connection settings ──────────────────────────────────────────────────
    private int connectionTimeout = 30000;  // 30 seconds
    private int readTimeout = 60000;        // 60 seconds
    private int maxRetries = 3;
    private int pageSize = 100;

    // ── Proxy settings ───────────────────────────────────────────────────────
    private String proxyHost;
    private int proxyPort = 0;
    private String proxyUsername;
    private GuardedString proxyPassword;

    // ── TLS settings ────────────────────────────────────────────────────────
    private boolean trustAllCertificates = false;

    // ════════════════════════════════════════════════════════════════════════
    // Getters and Setters with midPoint annotations
    // ════════════════════════════════════════════════════════════════════════

    @ConfigurationProperty(
        displayMessageKey = "scimEndpoint.display",
        helpMessageKey = "scimEndpoint.help",
        required = true,
        order = 1
    )
    public String getScimEndpoint() { return scimEndpoint; }
    public void setScimEndpoint(String scimEndpoint) { this.scimEndpoint = scimEndpoint; }

    @ConfigurationProperty(
        displayMessageKey = "scimVersion.display",
        helpMessageKey = "scimVersion.help",
        required = false,
        order = 2
    )
    public String getScimVersion() { return scimVersion; }
    public void setScimVersion(String scimVersion) { this.scimVersion = scimVersion; }

    @ConfigurationProperty(
        displayMessageKey = "authenticationType.display",
        helpMessageKey = "authenticationType.help",
        required = true,
        order = 3
    )
    public String getAuthenticationType() { return authenticationType; }
    public void setAuthenticationType(String authenticationType) { this.authenticationType = authenticationType; }

    @ConfigurationProperty(
        displayMessageKey = "bearerToken.display",
        helpMessageKey = "bearerToken.help",
        confidential = true,
        required = false,
        order = 4
    )
    public GuardedString getBearerToken() { return bearerToken; }
    public void setBearerToken(GuardedString bearerToken) { this.bearerToken = bearerToken; }

    @ConfigurationProperty(order = 5)
    public String getClientId() { return clientId; }
    public void setClientId(String clientId) { this.clientId = clientId; }

    @ConfigurationProperty(confidential = true, order = 6)
    public GuardedString getClientSecret() { return clientSecret; }
    public void setClientSecret(GuardedString clientSecret) { this.clientSecret = clientSecret; }

    @ConfigurationProperty(order = 7)
    public String getLoginUrl() { return loginUrl; }
    public void setLoginUrl(String loginUrl) { this.loginUrl = loginUrl; }

    @ConfigurationProperty(order = 8)
    public String getGrantType() { return grantType; }
    public void setGrantType(String grantType) { this.grantType = grantType; }

    @ConfigurationProperty(order = 9)
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    @ConfigurationProperty(confidential = true, order = 10)
    public GuardedString getPassword() { return password; }
    public void setPassword(GuardedString password) { this.password = password; }

    @ConfigurationProperty(order = 11)
    public int getConnectionTimeout() { return connectionTimeout; }
    public void setConnectionTimeout(int connectionTimeout) { this.connectionTimeout = connectionTimeout; }

    @ConfigurationProperty(order = 12)
    public int getReadTimeout() { return readTimeout; }
    public void setReadTimeout(int readTimeout) { this.readTimeout = readTimeout; }

    @ConfigurationProperty(order = 13)
    public int getMaxRetries() { return maxRetries; }
    public void setMaxRetries(int maxRetries) { this.maxRetries = maxRetries; }

    @ConfigurationProperty(order = 14)
    public int getPageSize() { return pageSize; }
    public void setPageSize(int pageSize) { this.pageSize = pageSize; }

    @ConfigurationProperty(order = 15)
    public String getProxyHost() { return proxyHost; }
    public void setProxyHost(String proxyHost) { this.proxyHost = proxyHost; }

    @ConfigurationProperty(order = 16)
    public int getProxyPort() { return proxyPort; }
    public void setProxyPort(int proxyPort) { this.proxyPort = proxyPort; }

    @ConfigurationProperty(order = 17)
    public String getProxyUsername() { return proxyUsername; }
    public void setProxyUsername(String proxyUsername) { this.proxyUsername = proxyUsername; }

    @ConfigurationProperty(confidential = true, order = 18)
    public GuardedString getProxyPassword() { return proxyPassword; }
    public void setProxyPassword(GuardedString proxyPassword) { this.proxyPassword = proxyPassword; }

    @ConfigurationProperty(order = 19)
    public boolean isTrustAllCertificates() { return trustAllCertificates; }
    public void setTrustAllCertificates(boolean trustAllCertificates) { this.trustAllCertificates = trustAllCertificates; }

    @Override
    public void validate() {
        if (scimEndpoint == null || scimEndpoint.trim().isEmpty()) {
            throw new IllegalArgumentException("SCIM Endpoint must not be empty");
        }
        if (!scimEndpoint.startsWith("https://")) {
            throw new IllegalArgumentException("SCIM Endpoint must use HTTPS");
        }
        if ("BEARER_TOKEN".equals(authenticationType) && bearerToken == null) {
            throw new IllegalArgumentException("Bearer Token is required when authentication type is BEARER_TOKEN");
        }
        if ("BASIC".equals(authenticationType) && (username == null || password == null)) {
            throw new IllegalArgumentException("Username and Password required for BASIC authentication");
        }
        if ("OAUTH2".equals(authenticationType) && (clientId == null || clientSecret == null || loginUrl == null)) {
            throw new IllegalArgumentException("Client ID, Client Secret, and Login URL required for OAUTH2");
        }
    }
}
