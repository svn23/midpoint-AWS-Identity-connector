# AWS Identity Center SCIM 2.0 Connector for midPoint

[![Java 11+](https://img.shields.io/badge/java-11%2B-blue)](https://openjdk.org/)
[![Maven](https://img.shields.io/badge/maven-3.8%2B-C71A36)](https://maven.apache.org/)
[![midPoint](https://img.shields.io/badge/midPoint-4.6%2B-green)](https://evolveum.com/midpoint/)
[![License](https://img.shields.io/badge/license-Apache%202.0-lightgrey)](LICENSE)

Production-grade [ICF/ConnId](https://connid.tirasa.net/) connector for provisioning users and groups
to [AWS IAM Identity Center](https://aws.amazon.com/iam/identity-center/) via [SCIM 2.0](https://tools.ietf.org/html/rfc7643).

---

## Supported Operations

| Operation       | Users | Groups |
|----------------|-------|--------|
| Create          | ✅    | ✅     |
| Read / Search   | ✅    | ✅     |
| Full Update     | ✅    | ❌     |
| Partial Update  | ✅    | ✅     |
| Delete          | ✅    | ✅     |
| Enable/Disable  | ✅    | N/A    |
| Group Membership| ✅    | ✅     |
| Schema Discovery| ✅    | ✅     |
| Test Connection | ✅    | ✅     |

---

## Prerequisites

- Java 11+
- Maven 3.8+
- midPoint 4.6+ (ICF/ConnId framework)
- AWS Identity Center enabled
- SCIM provisioning enabled in Identity Center

---

## Build Instructions

```bash
# 1. Clone the repository
git clone https://github.com/YOUR_USERNAME/aws-identity-center-scim-connector.git
cd aws-identity-center-scim-connector

# 2. Build the fat JAR
mvn clean package -DskipTests

# 3. Output JAR location
ls target/aws-identity-center-scim-connector-1.0.0.jar
```

---

## Deploy to midPoint

### Step 1: Copy JAR
```bash
# Linux / Docker
cp target/aws-identity-center-scim-connector-1.0.0.jar /opt/midpoint/var/icf-connectors/

# Docker
docker cp target/aws-identity-center-scim-connector-1.0.0.jar midpoint_container:/opt/midpoint/var/icf-connectors/
```

### Step 2: Restart midPoint
```bash
# Linux
systemctl restart midpoint

# Docker
docker restart midpoint_container
```

### Step 3: Verify Installation
1. Open midPoint → Configuration → Repository Objects → Connectors
2. Search for "SCIM"
3. You should see "AWS Identity Center SCIM 2.0 Connector" ✅

---

## Configure in midPoint

### Option A: Import XML (Recommended)
1. Open `midpoint-resource-config.xml`
2. Update these values:
   - `<scimEndpoint>` → your SCIM endpoint from Identity Center
   - `<clearValue>` → your access token
3. Go to midPoint → Resources → Import Resource → Upload XML

### Option B: GUI Wizard
1. midPoint → Resources → New Resource
2. Select: AWS Identity Center SCIM 2.0 Connector
3. Fill in:

| Field               | Value                                                                 |
|---------------------|-----------------------------------------------------------------------|
| SCIM Endpoint       | `https://scim.ap-south-1.amazonaws.com/{instance-id}/scim/v2`       |
| SCIM Version        | `v2`                                                                  |
| Authentication Type | `BEARER_TOKEN`                                                        |
| Bearer Token        | Your access token from Identity Center                               |
| Connection Timeout  | `30000`                                                               |
| Read Timeout        | `60000`                                                               |
| Max Retries         | `3`                                                                   |
| Page Size           | `100`                                                                 |
| Proxy Host          | Leave blank                                                           |
| Proxy Port          | `0`                                                                   |

4. Click **Test Connection** → should show ✅
5. Configure schema mappings
6. Save

---

## Getting AWS Credentials

### SCIM Endpoint + Token
1. AWS Console → IAM Identity Center → Settings
2. Click "Identity source" tab
3. Scroll to "Automatic provisioning"
4. Click "Enable"
5. Copy:
   - **SCIM endpoint** (IPv4): `https://scim.ap-south-1.amazonaws.com/.../scim/v2`
   - **Access token** → save securely, shown only once!

---

## Attribute Mapping Reference

| midPoint Attribute    | SCIM Attribute        | AWS Identity Center Field |
|-----------------------|-----------------------|---------------------------|
| `name`                | `userName`            | Username                  |
| `givenName`           | `name.givenName`      | First Name                |
| `familyName`          | `name.familyName`     | Last Name                 |
| `fullName`            | `displayName`         | Display Name              |
| `emailAddress`        | `emails[0].value`     | Email                     |
| `telephoneNumber`     | `phoneNumbers[0]`     | Phone                     |
| `organization`        | `organization`        | Organization              |
| `organizationalUnit`  | `department`          | Department                |
| `title`               | `title`               | Job Title                 |
| `activation/status`   | `active`              | Enabled/Disabled          |

---

## Troubleshooting

| Error                  | Cause                        | Fix                                      |
|------------------------|------------------------------|------------------------------------------|
| 401 Unauthorized       | Invalid/expired token        | Regenerate token in Identity Center      |
| 403 Forbidden          | Wrong SCIM endpoint          | Verify endpoint URL                      |
| 409 Conflict           | User already exists          | Check for duplicate userName/email       |
| Connection test fails  | Network/firewall issue       | Check midPoint can reach AWS SCIM endpoint|
| Connector not found    | JAR not loaded               | Restart midPoint, check icf-connectors/  |

---

## Project Structure

```
aws-identity-center-scim-connector/
├── pom.xml                                          # Maven build file
├── README.md                                        # This file
├── LICENSE                                          # Apache 2.0 license
├── midpoint-resource-config.xml                     # Import this into midPoint
└── src/
    └── main/
        ├── java/com/connector/scim/
        │   ├── connector/
        │   │   ├── ScimConnector.java               # Main connector class
        │   │   └── ScimConfiguration.java           # Configuration properties
        │   ├── client/
        │   │   └── ScimClient.java                  # HTTP SCIM client
        │   └── util/
        │       └── ScimObjectBuilder.java           # Object conversion utilities
        └── resources/
            ├── Messages.properties                  # Display labels
            └── META-INF/services/
                └── org.identityconnectors...        # ConnId service loader
```

---

## Token Rotation

AWS SCIM tokens do not auto-rotate. When your token expires or you rotate it:

1. Identity Center → Settings → Automatic provisioning → **Rotate token**
2. Copy new token
3. In midPoint → Resources → AWS Identity Center → Edit connector config
4. Update Bearer Token value
5. Test connection ✅

---

## Version

| Component   | Version |
|-------------|---------|
| Connector   | 1.0.0   |
| SCIM        | 2.0     |
| ConnId      | 1.5.2.0 |
| Java        | 11+     |
| midPoint    | 4.6+    |

## License

Licensed under the [Apache License 2.0](LICENSE).
