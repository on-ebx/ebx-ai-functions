# Install and uninstall ebx-ai-functions

One file to copy, nothing to configure. About five minutes. Uninstalling is one click and one file to delete.

## Before you start

- ON EBX **6.3.0 GP** or later, with at least one working AI model in **Administration › AI and Assistants › AI Assistants
  administration** (see [OPERATIONS.md](OPERATIONS.md#3-configuration) if it still lists a model OpenAI has retired, such as GPT-5 or
  GPT-5 mini).
- Access to the server's Tomcat folder (`webapps`) and, to run the tests, to the EBX home folder.
- Optional: the **Layout Designer** module (`ebx-layout-designer`). With it you get the designed forms and the AI functions explorer;
  without it, EBX's standard forms are used and everything else works the same.

## Install

### 1. Download

From the [latest release](https://github.com/on-ebx/ebx-ai-functions/releases/latest), download **`ebx-ai-functions.war`**.

To check the download (optional), compare it with the release's `SHA256SUMS`:

```bash
shasum -a 256 ebx-ai-functions.war        # macOS
sha256sum ebx-ai-functions.war            # Linux
```

### 2. Copy it into Tomcat

```bash
cp ebx-ai-functions.war <tomcat>/webapps/
```

Keep the name `ebx-ai-functions.war`.

- **Development mode** (`backend.mode=development` in `ebx.properties`): if EBX is running, Tomcat deploys the war and the module sets
  itself up within a few seconds. No restart.
- **Production mode**: restart EBX once.

### 3. Add your OpenAI key (only to run the tests)

The AI Assistant itself uses the AI models configured in EBX. The **Test the function** screen calls OpenAI directly and reads the key
from a file on the server, never from EBX:

```bash
printf '%s' 'sk-...' > <EBX home>/openai-license.txt
chmod 600 <EBX home>/openai-license.txt
```

Skip this step if FastTrack's `openai-license.txt` is already in the EBX home. Another file can be named later in
**AI Functions › Settings**.

### Check that it works

1. Sign in to EBX. In the perspective selector, open **AI Functions**.
2. You see the AI functions (27 cards in the explorer, or the Functions table without the Layout Designer).
3. Open a function, click **Test the function**, then **Test with GPT-6.1 Terra**: the tests run and a pass rate appears.
4. Optional: in **Try on demo data › Persons**, open a record, click **Open the AI Assistant**, then **Execute**.

The module writes what it set up in `<EBX home>/ai-functions/ai-functions.log` (and in `ebxLog/kernel.log`), for example:

```
INFO  [ai-functions] module 1.1.0 starting
INFO  [ai-functions] dataspace AIFunctions created
INFO  [ai-functions] library pack core 2.2.4: 27 function(s) added, 0 upgraded, 0 retired, 0 unchanged
INFO  [ai-functions] Layout Designer forms: 10 created, 0 updated, 0 kept
INFO  [ai-functions] perspective AIFunctions installed (19 menu items)
INFO  [ai-functions] AI Functions dataspace opened to [Steward, User, Requester]
```

### What the module sets up by itself

Nothing below needs a manual step. It is created at the first start and completed at later starts, never overwriting what your
users or administrators changed.

| What | Details |
|---|---|
| Dataspace **AI Functions** | Holds the library and the demo data. |
| **AI Function Library** | 27 functions, their inputs, outputs and settings, 131 tests. |
| **AI Function Demo** | Organizations, Items, Persons, Notes with sample rows and every function installed (they use the first AI model of the AI Assistant administration). |
| Perspective **AI Functions** | For administrators, Data Stewards, Business Users and Requesters. |
| Forms and explorer | In the Layout Designer, when it is installed. |
| Permissions | Data Stewards change the library; Business Users and Requesters read it, run tests and try the functions on the demo data. Rules are added only where none exist. |

### Who can do what

| | Administrator | Data Steward | Business User, Requester |
|---|---|---|---|
| Browse and test the functions, try your own values | ✓ | ✓ | ✓ |
| Try them on the demo data | ✓ | ✓ | ✓ |
| Change a function, add tests | ✓ | ✓ | |
| Add a function to a table built in EBX (Data Model Assistant) | ✓ | ✓ (with the right to publish that model) | |
| Add a function to a table whose model is a module's file | ✓ | | |
| Download a package for the data model administrator | ✓ | ✓ | ✓ (from a use a Data Steward prepared) |
| Remove AI Functions from the server | ✓ | | |

The full guide for users is in the module: **AI Functions › Settings › Documentation** (English and French).

### Options

Set as JVM options of Tomcat (`-D...`); none is needed.

| Option | Default | Effect |
|---|---|---|
| `-Debx.aifunctions.editors=Steward,OtherRole` | `Steward` | Roles that may change the library, besides administrators. |
| `-Debx.aifunctions.grantDataspace=false` | `true` | Do not add any permission; set them yourself. |
| `-Debx.aifunctions.perspective=false` | `true` | Do not create the perspective. |
| `-Debx.aifunctions.dataspace=<key>` | `AIFunctions` | Another key for the dataspace. |

### If something is not right

| You see | Do this |
|---|---|
| No **AI Functions** perspective | Check that `webapps/ebx-ai-functions/` exists and read `<EBX home>/ai-functions/ai-functions.log`; in production mode, restart EBX. |
| The perspective's menu is empty for a user | The user's profile is not one of the perspective's (Administration › User interface › Perspectives › AI Functions). |
| Tests say the OpenAI key is missing | Step 3. |
| Tests or the AI Assistant say a model does not exist or was deprecated | The model was retired by OpenAI: choose a current one in the AI Assistant administration ([OPERATIONS.md](OPERATIONS.md#3-configuration)). |
| Anything else | [OPERATIONS.md](OPERATIONS.md#6-diagnosis), or open an issue with the log. |

## Uninstall

Two steps.

1. **Remove what the module set up.** As an administrator, open **AI Functions › Settings › Remove from this server**. The page lists
   what will be removed and what is kept. Click **Remove AI Functions from this server**, then click again to confirm.
2. **Delete the module file.** Delete `<tomcat>/webapps/ebx-ai-functions.war` (the page shows its path). Tomcat removes the module within
   a few seconds; in production mode, restart EBX.

| Removed by step 1 | Kept |
|---|---|
| The AI Functions dataspace: library, tests, test runs, *Used on tables*, demo data | **Functions installed on your tables**: they stay in those tables' AI Assistant and keep working, as standard EBX AI Assistant functions. In data models that are files of a module, only the two comment lines the module wrote around each one are taken out. |
| The AI Functions perspective | `<EBX home>/ai-functions/`: the log, `changes.log` and the backups of the files the module changed (delete the folder if you do not need them). |
| The module's forms and explorer in the Layout Designer | Your data models, data, permissions and other modules. |
| The access rows the module added for the perspective's profiles | |

- To take a function off a table as well, do it before step 1: in **Used on tables**, open it, then **Review and install › Remove from
  the table**.
- If EBX restarts between step 1 and step 2, the module sets itself up again: run step 1 again, then delete the war.
- Installing the module again later sets up a new library with the same functions. A function it finds on a table under the same name
  is taken over (replaced in place, same number) when you use that function on that table again: no duplicate.
- Without the **Remove from this server** page (for example the war is already gone): delete the AI Functions dataspace in
  Administration › Dataspaces, the AI Functions perspective in Administration › User interface › Perspectives, and the Layout Designer
  rows labelled `(ebx-ai-functions rN)`.

## Upgrade

Replace `webapps/ebx-ai-functions.war` with the new one. Details and rollback: [UPGRADE.md](UPGRADE.md).
