package com.connector.scim.client;

import com.connector.scim.connector.ScimConfiguration;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.hc.client5.http.classic.methods.*;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.routing.DefaultProxyRoutePlanner;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.identityconnectors.common.security.GuardedString;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.apache.hc.core5.http.ParseException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * HTTP Client for SCIM 2.0 API communication with AWS Identity Center
 */
public class ScimClient {

    private static final Logger LOG = LoggerFactory.getLogger(ScimClient.class);

    private final ScimConfiguration config;
    private final ObjectMapper objectMapper;
    private final CloseableHttpClient httpClient;
    private final String baseUrl;

    private static final String CONTENT_TYPE = "application/scim+json";
    private static final String SCIM_USERS   = "/Users";
    private static final String SCIM_GROUPS  = "/Groups";

    public ScimClient(ScimConfiguration config) {
        this.config       = config;
        this.objectMapper = new ObjectMapper();
        this.baseUrl      = config.getScimEndpoint().replaceAll("/$", "");
        this.httpClient   = buildHttpClient();
    }

    // ════════════════════════════════════════════════════════════════════════
    // USER OPERATIONS
    // ════════════════════════════════════════════════════════════════════════

    /** Create a new user */
    public JsonNode createUser(ObjectNode userPayload) throws IOException {
        LOG.info("Creating user: {}", userPayload.get("userName"));
        return executePost(baseUrl + SCIM_USERS, userPayload);
    }

    /** Get a single user by ID */
    public JsonNode getUser(String userId) throws IOException {
        LOG.info("Fetching user: {}", userId);
        return executeGet(baseUrl + SCIM_USERS + "/" + userId);
    }

    /** List all users with pagination */
    public JsonNode listUsers(int startIndex, int count) throws IOException {
        LOG.info("Listing users: startIndex={}, count={}", startIndex, count);
        String url = baseUrl + SCIM_USERS + "?startIndex=" + startIndex + "&count=" + count;
        return executeGet(url);
    }

    /** List users with filter */
    public JsonNode listUsersWithFilter(String filter) throws IOException {
        LOG.info("Listing users with filter: {}", filter);
        String encodedFilter = filter.replace(" ", "%20").replace("\"", "%22");
        String url = baseUrl + SCIM_USERS + "?filter=" + encodedFilter;
        return executeGet(url);
    }

    /** Full update - replace all user attributes (PUT) */
    public JsonNode updateUser(String userId, ObjectNode userPayload) throws IOException {
        LOG.info("Full update user: {}", userId);
        return executePut(baseUrl + SCIM_USERS + "/" + userId, userPayload);
    }

    /** Partial update - update specific user attributes (PATCH) */
    public JsonNode patchUser(String userId, ObjectNode patchPayload) throws IOException {
        LOG.info("Partial update user: {}", userId);
        return executePatch(baseUrl + SCIM_USERS + "/" + userId, patchPayload);
    }

    /** Delete a user */
    public void deleteUser(String userId) throws IOException {
        LOG.info("Deleting user: {}", userId);
        executeDelete(baseUrl + SCIM_USERS + "/" + userId);
    }

    /** Enable or disable a user */
    public JsonNode setUserActive(String userId, boolean active) throws IOException {
        LOG.info("{} user: {}", active ? "Enabling" : "Disabling", userId);
        ObjectNode patch = objectMapper.createObjectNode();
        patch.putArray("schemas").add("urn:ietf:params:scim:api:messages:2.0:PatchOp");
        ObjectNode op = objectMapper.createObjectNode();
        op.put("op", "replace");
        op.put("path", "active");
        op.put("value", active);
        patch.putArray("Operations").add(op);
        return executePatch(baseUrl + SCIM_USERS + "/" + userId, patch);
    }

    // ════════════════════════════════════════════════════════════════════════
    // GROUP OPERATIONS
    // ════════════════════════════════════════════════════════════════════════

    /** Create a new group */
    public JsonNode createGroup(ObjectNode groupPayload) throws IOException {
        LOG.info("Creating group: {}", groupPayload.get("displayName"));
        return executePost(baseUrl + SCIM_GROUPS, groupPayload);
    }

    /** Get a single group by ID */
    public JsonNode getGroup(String groupId) throws IOException {
        LOG.info("Fetching group: {}", groupId);
        return executeGet(baseUrl + SCIM_GROUPS + "/" + groupId);
    }

    /** List all groups */
    public JsonNode listGroups(int startIndex, int count) throws IOException {
        LOG.info("Listing groups: startIndex={}, count={}", startIndex, count);
        String url = baseUrl + SCIM_GROUPS + "?startIndex=" + startIndex + "&count=" + count;
        return executeGet(url);
    }

    /** Add a user to a group */
    public JsonNode addUserToGroup(String groupId, String userId) throws IOException {
        LOG.info("Adding user {} to group {}", userId, groupId);
        ObjectNode patch = buildGroupMemberPatch("add", userId);
        return executePatch(baseUrl + SCIM_GROUPS + "/" + groupId, patch);
    }

    /** Remove a user from a group */
    public JsonNode removeUserFromGroup(String groupId, String userId) throws IOException {
        LOG.info("Removing user {} from group {}", userId, groupId);
        ObjectNode patch = objectMapper.createObjectNode();
        patch.putArray("schemas").add("urn:ietf:params:scim:api:messages:2.0:PatchOp");
        ObjectNode op = objectMapper.createObjectNode();
        op.put("op", "remove");
        op.put("path", "members[value eq \"" + userId + "\"]");
        patch.putArray("Operations").add(op);
        return executePatch(baseUrl + SCIM_GROUPS + "/" + groupId, patch);
    }

    /** Delete a group */
    public void deleteGroup(String groupId) throws IOException {
        LOG.info("Deleting group: {}", groupId);
        executeDelete(baseUrl + SCIM_GROUPS + "/" + groupId);
    }

    // ════════════════════════════════════════════════════════════════════════
    // CONNECTION TEST
    // ════════════════════════════════════════════════════════════════════════

    public void testConnection() throws IOException {
        LOG.info("Testing SCIM connection to: {}", baseUrl);
        JsonNode response = listUsers(1, 1);
        if (response == null) {
            throw new IOException("Connection test failed: null response");
        }
        LOG.info("Connection test successful");
    }

    // ════════════════════════════════════════════════════════════════════════
    // HTTP EXECUTION METHODS
    // ════════════════════════════════════════════════════════════════════════

    private JsonNode executeGet(String url) throws IOException {
        HttpGet request = new HttpGet(url);
        addAuthHeader(request);
        request.setHeader("Accept", CONTENT_TYPE);
        return execute(request);
    }

    private JsonNode executePost(String url, ObjectNode body) throws IOException {
        HttpPost request = new HttpPost(url);
        addAuthHeader(request);
        request.setHeader("Content-Type", CONTENT_TYPE);
        request.setHeader("Accept", CONTENT_TYPE);
        request.setEntity(new StringEntity(objectMapper.writeValueAsString(body), StandardCharsets.UTF_8));
        return execute(request);
    }

    private JsonNode executePut(String url, ObjectNode body) throws IOException {
        HttpPut request = new HttpPut(url);
        addAuthHeader(request);
        request.setHeader("Content-Type", CONTENT_TYPE);
        request.setHeader("Accept", CONTENT_TYPE);
        request.setEntity(new StringEntity(objectMapper.writeValueAsString(body), StandardCharsets.UTF_8));
        return execute(request);
    }

    private JsonNode executePatch(String url, ObjectNode body) throws IOException {
        HttpPatch request = new HttpPatch(url);
        addAuthHeader(request);
        request.setHeader("Content-Type", CONTENT_TYPE);
        request.setHeader("Accept", CONTENT_TYPE);
        request.setEntity(new StringEntity(objectMapper.writeValueAsString(body), StandardCharsets.UTF_8));
        return execute(request);
    }

    private void executeDelete(String url) throws IOException {
        HttpDelete request = new HttpDelete(url);
        addAuthHeader(request);
        try (CloseableHttpResponse response = httpClient.execute(request)) {
            int statusCode = response.getCode();
            if (statusCode != 204) {
                String body;
                try {
                    body = EntityUtils.toString(response.getEntity());
                } catch (ParseException e) {
                    throw new IOException("Failed to parse response entity", e);
                }
                throw new IOException("Delete failed with status " + statusCode + ": " + body);
            }
        }
    }

    private JsonNode execute(org.apache.hc.core5.http.ClassicHttpRequest request) throws IOException {
        int attempt = 0;
        IOException lastException = null;

        while (attempt < config.getMaxRetries()) {
            attempt++;
            try (CloseableHttpResponse response = httpClient.execute(request)) {
                int statusCode = response.getCode();
                String responseBody;
                if (response.getEntity() != null) {
                    try {
                        responseBody = EntityUtils.toString(response.getEntity());
                    } catch (ParseException e) {
                        throw new IOException("Failed to parse response entity", e);
                    }
                } else {
                    responseBody = "";
                }

                LOG.debug("SCIM response [{}]: {}", statusCode, responseBody);

                if (statusCode >= 200 && statusCode < 300) {
                    if (responseBody.isEmpty()) return null;
                    return objectMapper.readTree(responseBody);
                } else if (statusCode == 429) {
                    // Rate limited — wait and retry
                    LOG.warn("Rate limited, attempt {}/{}", attempt, config.getMaxRetries());
                    Thread.sleep(2000L * attempt);
                } else {
                    throw new IOException("SCIM API error [" + statusCode + "]: " + responseBody);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Request interrupted", e);
            }
        }
        throw new IOException("Max retries exceeded", lastException);
    }

    // ════════════════════════════════════════════════════════════════════════
    // HELPER METHODS
    // ════════════════════════════════════════════════════════════════════════

    private void addAuthHeader(org.apache.hc.core5.http.HttpRequest request) {
        String authType = config.getAuthenticationType();

        if ("BEARER_TOKEN".equals(authType)) {
            GuardedString token = config.getBearerToken();
            final StringBuilder sb = new StringBuilder();
            token.access(chars -> sb.append(new String(chars)));
            request.setHeader("Authorization", "Bearer " + sb);

        } else if ("BASIC".equals(authType)) {
            String credentials = config.getUsername() + ":";
            final StringBuilder pass = new StringBuilder();
            config.getPassword().access(chars -> pass.append(new String(chars)));
            credentials += pass.toString();
            String encoded = java.util.Base64.getEncoder()
                    .encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
            request.setHeader("Authorization", "Basic " + encoded);
        }
        // OAUTH2 would refresh token dynamically — extend here if needed
    }

    private ObjectNode buildGroupMemberPatch(String op, String userId) {
        ObjectNode patch = objectMapper.createObjectNode();
        patch.putArray("schemas").add("urn:ietf:params:scim:api:messages:2.0:PatchOp");
        ObjectNode operation = objectMapper.createObjectNode();
        operation.put("op", op);
        operation.put("path", "members");
        ObjectNode member = objectMapper.createObjectNode();
        member.put("value", userId);
        operation.putArray("value").add(member);
        patch.putArray("Operations").add(operation);
        return patch;
    }

    private CloseableHttpClient buildHttpClient() {
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectionRequestTimeout(config.getConnectionTimeout(), TimeUnit.MILLISECONDS)
                .setResponseTimeout(config.getReadTimeout(), TimeUnit.MILLISECONDS)
                .build();

        var builder = HttpClients.custom()
                .setDefaultRequestConfig(requestConfig);

        // Proxy configuration
        if (config.getProxyHost() != null && !config.getProxyHost().isEmpty()) {
            HttpHost proxy = new HttpHost(config.getProxyHost(), config.getProxyPort());
            builder.setRoutePlanner(new DefaultProxyRoutePlanner(proxy));
            LOG.info("Using proxy: {}:{}", config.getProxyHost(), config.getProxyPort());
        }

        return builder.build();
    }

    public void close() {
        try {
            if (httpClient != null) httpClient.close();
        } catch (IOException e) {
            LOG.warn("Error closing HTTP client", e);
        }
    }
}
