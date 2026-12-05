# Install ebx-ai-functions

One file to copy, nothing to configure. About five minutes.

## Before you start

- ON EBX **6.3.0 GP** or later, with at least one AI model in **Administration › AI and Assistants › AI Assistants administration**.
- Access to the server's Tomcat folder (`webapps`) and to the EBX home folder.
- Optional: the **Layout Designer** module (`ebx-layout-designer`). With it you get the designed forms and the AI functions explorer;
  without it, EBX's standard forms are used and everything else works the same.

## 1. Download

From the [latest release](https://github.com/on-ebx/ebx-ai-functions/releases/latest), download **`ebx-ai-functions.war`**.

To check the download (optional), compare it with the release's `SHA256SUMS`:

```bash
shasum -a 256 ebx-ai-functions.war        # macOS
sha256sum ebx-ai-functions.war            # Linux
```

## 2. Copy it into Tomcat

```bash
cp ebx-ai-functions.war <tomcat>/webapps/
```

Keep the name `ebx-ai-functions.war`. If EBX is running, Tomcat deploys it within a few seconds; otherwise start EBX.
On a server in production mode, restart EBX once after the first copy.

## 3. Add your OpenAI key (only to run the tests)

The AI Assistant itself uses the AI models already configured in EBX. The **Test the function** screen calls OpenAI directly and reads
the key from a file on the server, never from EBX:

```bash
printf '%s' 'sk-...' > <EBX home>/openai-license.txt
chmod 600 <EBX home>/openai-license.txt
```

Skip this step if FastTrack's `openai-license.txt` is already in the EBX home. Another location can be set later in
**AI Functions › Settings**.

## Check that it works

1. Sign in to EBX. In the perspective selector, open **AI Functions**.
2. You see the AI functions (27 cards in the explorer, or the Functions table without the Layout Designer).
3. Open a function, click **Test the function**, then a model: the tests run and a pass rate appears.

The log `<EBX home>/ebxLog/ebx-ai-functions.log` shows what was set up, for example:

```
[ai-functions] module 1.0.0 starting
[ai-functions] library pack core 2.1.3: 27 function(s) added, ...
[ai-functions] perspective AIFunctions installed (12 menu items)
[ai-functions] AI Functions dataspace opened to [Steward, User, Requester]
[ai-functions] dataset AIFunctionDemo opened to [...]
```

## What the module sets up by itself

Nothing below needs a manual step. It is created at the first start and completed at later starts, never overwriting what your
users or administrators changed.

| What | Details |
|---|---|
| Dataspace **AI Functions** | Holds the library and the demo data. |
| **AI Function Library** | 27 functions, their inputs and outputs, 118 tests. |
| **AI Function Demo** | Organizations, Items, Persons, Notes with sample rows and every function installed, to try them safely. |
| Perspective **AI Functions** | For administrators, Data Stewards, Business Users and Requesters. |
| Forms and explorer | In the Layout Designer, when it is installed. |
| Permissions | Data Stewards change the library; Business Users and Requesters read it, run tests and try the functions on the demo data. Rules are added only where none exist. |

## Who can do what

| | Administrator | Data Steward | Business User, Requester |
|---|---|---|---|
| Browse and test the functions | ✓ | ✓ | ✓ |
| Try them on the demo data | ✓ | ✓ | ✓ |
| Change a function | ✓ | ✓ | |
| Add a function to a table built in EBX (Data Model Assistant) | ✓ | ✓ (with the right to publish that model) | |
| Add a function to a table whose model is a module's file | ✓ | | |

The full guide for users is in the module: **AI Functions › Settings › Documentation** (English and French).

## Options

Set as JVM options of Tomcat (`-D...`); none is needed.

| Option | Default | Effect |
|---|---|---|
| `-Debx.aifunctions.editors=Steward,OtherRole` | `Steward` | Roles that may change the library, besides administrators. |
| `-Debx.aifunctions.grantDataspace=false` | `true` | Do not add any permission; set them yourself. |
| `-Debx.aifunctions.perspective=false` | `true` | Do not create the perspective. |
| `-Debx.aifunctions.dataspace=<key>` | `AIFunctions` | Another key for the dataspace. |

## If something is not right

| You see | Do this |
|---|---|
| No **AI Functions** perspective | Check that `webapps/ebx-ai-functions/` exists and read the log above; in production mode, restart EBX. |
| The perspective's menu is empty for a user | The user's profile is not one of the perspective's (Administration › User interface › Perspectives › AI Functions). |
| Tests say the OpenAI key is missing | Step 3. |
| Anything else | [OPERATIONS.md](OPERATIONS.md#6-diagnosis), or open an issue with the log. |

## Upgrade, remove

- **Upgrade**: replace `webapps/ebx-ai-functions.war` with the new one. Details: [UPGRADE.md](UPGRADE.md).
- **Remove**: first remove the functions from your tables (**Used on tables › Review and install › Remove from the table**), then
  delete the war. Details: [UPGRADE.md](UPGRADE.md#rollback).
