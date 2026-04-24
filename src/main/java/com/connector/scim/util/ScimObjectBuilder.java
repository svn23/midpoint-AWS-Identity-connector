package com.connector.scim.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.identityconnectors.framework.common.objects.*;

import java.util.Set;

/**
 * Utility class to convert between midPoint ConnId objects and SCIM JSON payloads
 */
public class ScimObjectBuilder {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static final String SCHEMA_USER       = "urn:ietf:params:scim:schemas:core:2.0:User";
    public static final String SCHEMA_ENTERPRISE = "urn:ietf:params:scim:schemas:extension:enterprise:2.0:User";
    public static final String SCHEMA_GROUP      = "urn:ietf:params:scim:schemas:core:2.0:Group";
    public static final String SCHEMA_PATCH      = "urn:ietf:params:scim:api:messages:2.0:PatchOp";

    // ── Attribute name constants ─────────────────────────────────────────────
    public static final String ATTR_USERNAME      = "userName";
    public static final String ATTR_GIVEN_NAME    = "givenName";
    public static final String ATTR_FAMILY_NAME   = "familyName";
    public static final String ATTR_DISPLAY_NAME  = "displayName";
    public static final String ATTR_EMAIL         = "email";
    public static final String ATTR_ACTIVE        = "active";
    public static final String ATTR_ORGANIZATION  = "organization";
    public static final String ATTR_DEPARTMENT    = "department";
    public static final String ATTR_TITLE         = "title";
    public static final String ATTR_PHONE         = "phoneNumber";
    public static final String ATTR_EXTERNAL_ID   = "externalId";
    public static final String ATTR_USER_TYPE     = "userType";
    public static final String ATTR_LOCALE        = "locale";
    public static final String ATTR_TIMEZONE      = "timezone";

    // ════════════════════════════════════════════════════════════════════════
    // BUILD USER PAYLOAD FROM MIDPOINT ATTRIBUTES
    // ════════════════════════════════════════════════════════════════════════

    public static ObjectNode buildUserPayload(String userName, Set<Attribute> attributes) {
        ObjectNode user = MAPPER.createObjectNode();

        // Schemas
        ArrayNode schemas = user.putArray("schemas");
        schemas.add(SCHEMA_USER);
        schemas.add(SCHEMA_ENTERPRISE);

        // Required: userName
        user.put(ATTR_USERNAME, userName);

        // Name object
        ObjectNode name = MAPPER.createObjectNode();
        String givenName  = getStringAttr(attributes, ATTR_GIVEN_NAME);
        String familyName = getStringAttr(attributes, ATTR_FAMILY_NAME);

        if (givenName  != null) name.put("givenName",  givenName);
        if (familyName != null) name.put("familyName", familyName);
        if (givenName  != null || familyName != null) {
            name.put("formatted", trim(givenName) + " " + trim(familyName));
            user.set("name", name);
        }

        // displayName
        String displayName = getStringAttr(attributes, ATTR_DISPLAY_NAME);
        if (displayName != null) {
            user.put("displayName", displayName);
        } else if (givenName != null || familyName != null) {
            user.put("displayName", trim(givenName) + " " + trim(familyName));
        }

        // Emails
        String email = getStringAttr(attributes, ATTR_EMAIL);
        if (email != null) {
            ArrayNode emails = user.putArray("emails");
            ObjectNode emailObj = MAPPER.createObjectNode();
            emailObj.put("value",   email);
            emailObj.put("type",    "work");
            emailObj.put("primary", true);
            emails.add(emailObj);
        }

        // Phone numbers
        String phone = getStringAttr(attributes, ATTR_PHONE);
        if (phone != null) {
            ArrayNode phones = user.putArray("phoneNumbers");
            ObjectNode phoneObj = MAPPER.createObjectNode();
            phoneObj.put("value", phone);
            phoneObj.put("type",  "work");
            phones.add(phoneObj);
        }

        // active
        Boolean active = getBooleanAttr(attributes, ATTR_ACTIVE);
        user.put("active", active != null ? active : true);

        // Optional scalar fields
        String title    = getStringAttr(attributes, ATTR_TITLE);
        String userType = getStringAttr(attributes, ATTR_USER_TYPE);
        String locale   = getStringAttr(attributes, ATTR_LOCALE);
        String timezone = getStringAttr(attributes, ATTR_TIMEZONE);
        String extId    = getStringAttr(attributes, ATTR_EXTERNAL_ID);

        if (title    != null) user.put("title",      title);
        if (userType != null) user.put("userType",   userType);
        if (locale   != null) user.put("locale",     locale);
        if (timezone != null) user.put("timezone",   timezone);
        if (extId    != null) user.put("externalId", extId);

        // Enterprise extension
        String org  = getStringAttr(attributes, ATTR_ORGANIZATION);
        String dept = getStringAttr(attributes, ATTR_DEPARTMENT);
        if (org != null || dept != null) {
            ObjectNode enterprise = MAPPER.createObjectNode();
            if (org  != null) enterprise.put("organization", org);
            if (dept != null) enterprise.put("department",   dept);
            user.set(SCHEMA_ENTERPRISE, enterprise);
        }

        return user;
    }

    // ════════════════════════════════════════════════════════════════════════
    // BUILD GROUP PAYLOAD
    // ════════════════════════════════════════════════════════════════════════

    public static ObjectNode buildGroupPayload(String displayName) {
        ObjectNode group = MAPPER.createObjectNode();
        group.putArray("schemas").add(SCHEMA_GROUP);
        group.put("displayName", displayName);
        group.putArray("members");
        return group;
    }

    // ════════════════════════════════════════════════════════════════════════
    // CONVERT SCIM JSON → MIDPOINT ConnectorObject
    // ════════════════════════════════════════════════════════════════════════

    public static ConnectorObject toConnectorObject(JsonNode scimUser, ObjectClass objectClass) {
        ConnectorObjectBuilder builder = new ConnectorObjectBuilder();
        builder.setObjectClass(objectClass);

        // UID and Name (required by midPoint)
        String id       = textVal(scimUser, "id");
        String userName = textVal(scimUser, "userName");
        builder.setUid(id);
        builder.setName(userName);

        // Name fields
        JsonNode name = scimUser.path("name");
        if (!name.isMissingNode()) {
            addAttr(builder, ATTR_GIVEN_NAME,   name.path("givenName").asText(null));
            addAttr(builder, ATTR_FAMILY_NAME,  name.path("familyName").asText(null));
        }

        addAttr(builder, ATTR_DISPLAY_NAME, textVal(scimUser, "displayName"));
        addAttr(builder, ATTR_ACTIVE,       scimUser.path("active").asBoolean(true));
        addAttr(builder, ATTR_EXTERNAL_ID,  textVal(scimUser, "externalId"));
        addAttr(builder, ATTR_USER_TYPE,    textVal(scimUser, "userType"));
        addAttr(builder, ATTR_LOCALE,       textVal(scimUser, "locale"));
        addAttr(builder, ATTR_TIMEZONE,     textVal(scimUser, "timezone"));
        addAttr(builder, ATTR_TITLE,        textVal(scimUser, "title"));

        // Emails
        JsonNode emails = scimUser.path("emails");
        if (emails.isArray()) {
            for (JsonNode e : emails) {
                if (e.path("primary").asBoolean(false)) {
                    addAttr(builder, ATTR_EMAIL, e.path("value").asText(null));
                    break;
                }
            }
        }

        // Phone numbers
        JsonNode phones = scimUser.path("phoneNumbers");
        if (phones.isArray() && phones.size() > 0) {
            addAttr(builder, ATTR_PHONE, phones.get(0).path("value").asText(null));
        }

        // Enterprise extension
        JsonNode enterprise = scimUser.path(SCHEMA_ENTERPRISE);
        if (!enterprise.isMissingNode()) {
            addAttr(builder, ATTR_ORGANIZATION, enterprise.path("organization").asText(null));
            addAttr(builder, ATTR_DEPARTMENT,   enterprise.path("department").asText(null));
        }

        return builder.build();
    }

    public static ConnectorObject toGroupConnectorObject(JsonNode scimGroup) {
        ConnectorObjectBuilder builder = new ConnectorObjectBuilder();
        builder.setObjectClass(ObjectClass.GROUP);
        builder.setUid(textVal(scimGroup, "id"));
        builder.setName(textVal(scimGroup, "displayName"));

        // Members
        JsonNode members = scimGroup.path("members");
        if (members.isArray()) {
            for (JsonNode member : members) {
                builder.addAttribute(AttributeBuilder.build(
                    "members", member.path("value").asText()));
            }
        }
        return builder.build();
    }

    // ════════════════════════════════════════════════════════════════════════
    // SCHEMA DEFINITION FOR MIDPOINT
    // ════════════════════════════════════════════════════════════════════════

    public static void buildSchema(SchemaBuilder schemaBuilder) {
        // User schema
        ObjectClassInfoBuilder userBuilder = new ObjectClassInfoBuilder();
        userBuilder.setType(ObjectClass.ACCOUNT_NAME);

        addAttrInfo(userBuilder, ATTR_GIVEN_NAME,   String.class, false);
        addAttrInfo(userBuilder, ATTR_FAMILY_NAME,  String.class, false);
        addAttrInfo(userBuilder, ATTR_DISPLAY_NAME, String.class, false);
        addAttrInfo(userBuilder, ATTR_EMAIL,        String.class, false);
        addAttrInfo(userBuilder, ATTR_ACTIVE,       Boolean.class, false);
        addAttrInfo(userBuilder, ATTR_PHONE,        String.class, false);
        addAttrInfo(userBuilder, ATTR_ORGANIZATION, String.class, false);
        addAttrInfo(userBuilder, ATTR_DEPARTMENT,   String.class, false);
        addAttrInfo(userBuilder, ATTR_TITLE,        String.class, false);
        addAttrInfo(userBuilder, ATTR_USER_TYPE,    String.class, false);
        addAttrInfo(userBuilder, ATTR_LOCALE,       String.class, false);
        addAttrInfo(userBuilder, ATTR_TIMEZONE,     String.class, false);
        addAttrInfo(userBuilder, ATTR_EXTERNAL_ID,  String.class, false);

        schemaBuilder.defineObjectClass(userBuilder.build());

        // Group schema
        ObjectClassInfoBuilder groupBuilder = new ObjectClassInfoBuilder();
        groupBuilder.setType(ObjectClass.GROUP_NAME);
        addAttrInfo(groupBuilder, "members", String.class, false);
        schemaBuilder.defineObjectClass(groupBuilder.build());
    }

    // ════════════════════════════════════════════════════════════════════════
    // PRIVATE HELPERS
    // ════════════════════════════════════════════════════════════════════════

    private static String getStringAttr(Set<Attribute> attrs, String name) {
        for (Attribute attr : attrs) {
            if (attr.getName().equalsIgnoreCase(name) && attr.getValue() != null
                    && !attr.getValue().isEmpty()) {
                return attr.getValue().get(0).toString();
            }
        }
        return null;
    }

    private static Boolean getBooleanAttr(Set<Attribute> attrs, String name) {
        for (Attribute attr : attrs) {
            if (attr.getName().equalsIgnoreCase(name) && attr.getValue() != null
                    && !attr.getValue().isEmpty()) {
                Object val = attr.getValue().get(0);
                if (val instanceof Boolean) return (Boolean) val;
                return Boolean.parseBoolean(val.toString());
            }
        }
        return null;
    }

    private static String textVal(JsonNode node, String field) {
        JsonNode n = node.path(field);
        return n.isMissingNode() || n.isNull() ? null : n.asText();
    }

    private static void addAttr(ConnectorObjectBuilder b, String name, Object value) {
        if (value != null) b.addAttribute(AttributeBuilder.build(name, value));
    }

    private static void addAttrInfo(ObjectClassInfoBuilder b, String name,
                                    Class<?> type, boolean required) {
        AttributeInfoBuilder aib = new AttributeInfoBuilder(name, type);
        aib.setRequired(required);
        b.addAttributeInfo(aib.build());
    }

    private static String trim(String s) { return s != null ? s.trim() : ""; }
}
