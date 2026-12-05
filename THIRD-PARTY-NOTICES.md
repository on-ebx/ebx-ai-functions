# Third-party components

The war of this module embeds, unmodified, in `WEB-INF/lib`:

| Component | Version | Licence | Source |
|---|---|---|---|
| jackson-core | 2.18.12 | Apache License 2.0 | Maven Central, com.fasterxml.jackson.core |
| jackson-databind | 2.18.12 | Apache License 2.0 | Maven Central, com.fasterxml.jackson.core |
| jackson-annotations | 2.18.12 | Apache License 2.0 | Maven Central, com.fasterxml.jackson.core |

SHA-256 of each jar: tools/embedded-jars.sha256. jackson-core also includes small parts under the MIT licence (see the jar's
META-INF/LICENSE and NOTICE files). The Apache License 2.0 text is in LICENSE.

ON EBX itself (ebx.jar and the AI Assistant) is not part of this repository or of its release package.
