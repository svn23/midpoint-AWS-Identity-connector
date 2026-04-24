package com.connector.scim.connector;

import com.connector.scim.client.ScimClient;
import com.connector.scim.util.ScimObjectBuilder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.identityconnectors.common.logging.Log;
import org.identityconnectors.framework.common.exceptions.*;
import org.identityconnectors.framework.common.objects.*;
import org.identityconnectors.framework.common.objects.filter.*;
import org.identityconnectors.framework.spi.*;
import org.identityconnectors.framework.spi.operations.*;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * AWS Identity Center SCIM 2.0 Connector for midPoint
 *
 * Supports:
 *  - Create / Read / Update / Delete users
 *  - Create / Read / Delete groups
 *  - Add / Remove users from groups
 *  - Enable / Disable users
 *  - Schema discovery
 *  - Connection test
 */
@ConnectorClass(
    displayNameKey  = "ScimConnector.display",
    configurationClass = ScimConfiguration.class
)
public class ScimConnector implements Connector,
        CreateOp, UpdateOp, DeleteOp, SearchOp<Filter>,
        SchemaOp, TestOp, UpdateAttributeValuesOp {

    private static final Log LOG = Log.getLog(ScimConnector.class);

    private ScimConfiguration config;
    private ScimClient client;

    // ════════════════════════════════════════════════════════════════════════
    // LIFECYCLE
    // ════════════════════════════════════════════════════════════════════════

    @Override
    public void init(Configuration configuration) {
        this.config = (ScimConfiguration) configuration;
        this.config.validate();
        this.client = new ScimClient(this.config);
        LOG.info("ScimConnector initialized for endpoint: {0}", config.getScimEndpoint());
    }

    @Override
    public Configuration getConfiguration() {
        return config;
    }

    @Override
    public void dispose() {
        if (client != null) {
            client.close();
            LOG.info("ScimConnector disposed");
        }
    }

    // ════════════════════════════════════════════════════════════════════════
    // TEST CONNECTION
    // ════════════════════════════════════════════════════════════════════════

    @Override
    public void test() {
        try {
            client.testConnection();
            LOG.info("Connection test passed");
        } catch (IOException e) {
            throw new ConnectorIOException("Connection test failed: " + e.getMessage(), e);
        }
    }

    // ════════════════════════════════════════════════════════════════════════
    // SCHEMA
    // ════════════════════════════════════════════════════════════════════════

    @Override
    public Schema schema() {
        SchemaBuilder schemaBuilder = new SchemaBuilder(ScimConnector.class);
        ScimObjectBuilder.buildSchema(schemaBuilder);
        return schemaBuilder.build();
    }

    // ════════════════════════════════════════════════════════════════════════
    // CREATE
    // ════════════════════════════════════════════════════════════════════════

    @Override
    public Uid create(ObjectClass objectClass, Set<Attribute> attributes, OperationOptions options) {
        LOG.info("CREATE operation on: {0}", objectClass.getObjectClassValue());
        try {
            if (ObjectClass.ACCOUNT.equals(objectClass)) {
                return createUser(attributes);
            } else if (ObjectClass.GROUP.equals(objectClass)) {
                return createGroup(attributes);
            }
            throw new UnsupportedOperationException("Unsupported object class: " + objectClass);
        } catch (IOException e) {
            throw new ConnectorIOException("Create failed: " + e.getMessage(), e);
        }
    }

    private Uid createUser(Set<Attribute> attributes) throws IOException {
        String userName = getName(attributes);
        if (userName == null || userName.isEmpty()) {
            throw new InvalidAttributeValueException("userName (__NAME__) is required");
        }
        ObjectNode payload = ScimObjectBuilder.buildUserPayload(userName, attributes);
        JsonNode response  = client.createUser(payload);
        String id = response.path("id").asText();
        LOG.info("Created user with ID: {0}", id);
        return new Uid(id);
    }

    private Uid createGroup(Set<Attribute> attributes) throws IOException {
        String displayName = getName(attributes);
        if (displayName == null || displayName.isEmpty()) {
            throw new InvalidAttributeValueException("displayName (__NAME__) is required for groups");
        }
        ObjectNode payload = ScimObjectBuilder.buildGroupPayload(displayName);
        JsonNode response  = client.createGroup(payload);
        String id = response.path("id").asText();
        LOG.info("Created group with ID: {0}", id);
        return new Uid(id);
    }

    // ════════════════════════════════════════════════════════════════════════
    // UPDATE
    // ════════════════════════════════════════════════════════════════════════

    @Override
    public Uid update(ObjectClass objectClass, Uid uid, Set<Attribute> attributes, OperationOptions options) {
        LOG.info("UPDATE operation on: {0}, uid: {1}", objectClass.getObjectClassValue(), uid.getUidValue());
        try {
            if (ObjectClass.ACCOUNT.equals(objectClass)) {
                return updateUser(uid, attributes);
            } else if (ObjectClass.GROUP.equals(objectClass)) {
                // Group update — re-create name if changed
                return uid;
            }
            throw new UnsupportedOperationException("Unsupported object class: " + objectClass);
        } catch (IOException e) {
            throw new ConnectorIOException("Update failed: " + e.getMessage(), e);
        }
    }

    private Uid updateUser(Uid uid, Set<Attribute> attributes) throws IOException {
        // Check if only enabling/disabling
        for (Attribute attr : attributes) {
            if (OperationalAttributes.ENABLE_NAME.equals(attr.getName())) {
                boolean active = (Boolean) attr.getValue().get(0);
                client.setUserActive(uid.getUidValue(), active);
                return uid;
            }
        }

        // Get existing user first to merge
        JsonNode existing = client.getUser(uid.getUidValue());
        String userName   = existing.path("userName").asText();
        ObjectNode payload = ScimObjectBuilder.buildUserPayload(userName, attributes);
        client.updateUser(uid.getUidValue(), payload);
        return uid;
    }

    // ════════════════════════════════════════════════════════════════════════
    // ADD / REMOVE ATTRIBUTE VALUES (group membership)
    // ════════════════════════════════════════════════════════════════════════

    @Override
    public Uid addAttributeValues(ObjectClass objectClass, Uid uid,
                                   Set<Attribute> attributes, OperationOptions options) {
        try {
            if (ObjectClass.GROUP.equals(objectClass)) {
                for (Attribute attr : attributes) {
                    if ("members".equals(attr.getName())) {
                        for (Object member : attr.getValue()) {
                            client.addUserToGroup(uid.getUidValue(), member.toString());
                        }
                    }
                }
            }
        } catch (IOException e) {
            throw new ConnectorIOException("Add attribute values failed: " + e.getMessage(), e);
        }
        return uid;
    }

    @Override
    public Uid removeAttributeValues(ObjectClass objectClass, Uid uid,
                                      Set<Attribute> attributes, OperationOptions options) {
        try {
            if (ObjectClass.GROUP.equals(objectClass)) {
                for (Attribute attr : attributes) {
                    if ("members".equals(attr.getName())) {
                        for (Object member : attr.getValue()) {
                            client.removeUserFromGroup(uid.getUidValue(), member.toString());
                        }
                    }
                }
            }
        } catch (IOException e) {
            throw new ConnectorIOException("Remove attribute values failed: " + e.getMessage(), e);
        }
        return uid;
    }

    // ════════════════════════════════════════════════════════════════════════
    // DELETE
    // ════════════════════════════════════════════════════════════════════════

    @Override
    public void delete(ObjectClass objectClass, Uid uid, OperationOptions options) {
        LOG.info("DELETE operation on: {0}, uid: {1}", objectClass.getObjectClassValue(), uid.getUidValue());
        try {
            if (ObjectClass.ACCOUNT.equals(objectClass)) {
                client.deleteUser(uid.getUidValue());
            } else if (ObjectClass.GROUP.equals(objectClass)) {
                client.deleteGroup(uid.getUidValue());
            } else {
                throw new UnsupportedOperationException("Unsupported object class: " + objectClass);
            }
        } catch (IOException e) {
            throw new ConnectorIOException("Delete failed: " + e.getMessage(), e);
        }
    }

    // ════════════════════════════════════════════════════════════════════════
    // SEARCH
    // ════════════════════════════════════════════════════════════════════════

    @Override
    public FilterTranslator<Filter> createFilterTranslator(ObjectClass objectClass, OperationOptions options) {
        return filter -> filter == null ? Collections.emptyList() : Collections.singletonList(filter);
    }

    @Override
    public void executeQuery(ObjectClass objectClass, Filter filter,
                              ResultsHandler handler, OperationOptions options) {
        LOG.info("SEARCH operation on: {0}", objectClass.getObjectClassValue());
        try {
            if (ObjectClass.ACCOUNT.equals(objectClass)) {
                searchUsers(filter, handler, options);
            } else if (ObjectClass.GROUP.equals(objectClass)) {
                searchGroups(filter, handler, options);
            } else {
                throw new UnsupportedOperationException("Unsupported object class: " + objectClass);
            }
        } catch (IOException e) {
            throw new ConnectorIOException("Search failed: " + e.getMessage(), e);
        }
    }

    private void searchUsers(Filter filter, ResultsHandler handler, OperationOptions options) throws IOException {
        // Single user by UID
        if (filter instanceof EqualsFilter) {
            EqualsFilter eq = (EqualsFilter) filter;
            if (Uid.NAME.equals(eq.getAttribute().getName())) {
                String uid = eq.getAttribute().getValue().get(0).toString();
                JsonNode user = client.getUser(uid);
                if (user != null) {
                    handler.handle(ScimObjectBuilder.toConnectorObject(user, ObjectClass.ACCOUNT));
                }
                return;
            }
            // Filter by userName
            if (Name.NAME.equals(eq.getAttribute().getName()) ||
                ScimObjectBuilder.ATTR_USERNAME.equals(eq.getAttribute().getName())) {
                String userName = eq.getAttribute().getValue().get(0).toString();
                JsonNode result = client.listUsersWithFilter("userName eq \"" + userName + "\"");
                processListResult(result, handler, ObjectClass.ACCOUNT);
                return;
            }
        }

        // List all users with pagination
        int pageSize   = config.getPageSize();
        int startIndex = 1;
        boolean hasMore = true;

        while (hasMore) {
            JsonNode result = client.listUsers(startIndex, pageSize);
            int processed  = processListResult(result, handler, ObjectClass.ACCOUNT);
            int total      = result.path("totalResults").asInt(0);
            startIndex    += pageSize;
            hasMore        = startIndex <= total;
        }
    }

    private void searchGroups(Filter filter, ResultsHandler handler, OperationOptions options) throws IOException {
        if (filter instanceof EqualsFilter) {
            EqualsFilter eq = (EqualsFilter) filter;
            if (Uid.NAME.equals(eq.getAttribute().getName())) {
                String uid    = eq.getAttribute().getValue().get(0).toString();
                JsonNode group = client.getGroup(uid);
                if (group != null) {
                    handler.handle(ScimObjectBuilder.toGroupConnectorObject(group));
                }
                return;
            }
        }

        int pageSize   = config.getPageSize();
        int startIndex = 1;
        boolean hasMore = true;

        while (hasMore) {
            JsonNode result = client.listGroups(startIndex, pageSize);
            JsonNode resources = result.path("Resources");
            if (resources.isArray()) {
                for (JsonNode group : resources) {
                    handler.handle(ScimObjectBuilder.toGroupConnectorObject(group));
                }
            }
            int total  = result.path("totalResults").asInt(0);
            startIndex += pageSize;
            hasMore     = startIndex <= total;
        }
    }

    private int processListResult(JsonNode result, ResultsHandler handler, ObjectClass objectClass) {
        JsonNode resources = result.path("Resources");
        int count = 0;
        if (resources.isArray()) {
            for (JsonNode resource : resources) {
                handler.handle(ScimObjectBuilder.toConnectorObject(resource, objectClass));
                count++;
            }
        }
        return count;
    }

    // ════════════════════════════════════════════════════════════════════════
    // HELPERS
    // ════════════════════════════════════════════════════════════════════════

    private String getName(Set<Attribute> attributes) {
        for (Attribute attr : attributes) {
            if (Name.NAME.equals(attr.getName()) && attr.getValue() != null
                    && !attr.getValue().isEmpty()) {
                return attr.getValue().get(0).toString();
            }
        }
        return null;
    }
}
