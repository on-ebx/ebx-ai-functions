# Operations

## 1. Requirements

| Needed | Why |
|---|---|
| ON EBX **6.3.0 GP** or later, JDK 17+ | The AI Assistant (`ebx-assistant`) with its declarative functions and its data-model tools. |
| At least one AI model in **Administration › AI and Assistants › AI Assistants administration** that the provider still serves | The functions use these models; the tests use them and the library's default test model. |
| An OpenAI key in a file on the EBX server | Only for **Test the function** (the AI Assistant itself uses the key configured in EBX). |
| **Layout Designer** (`ebx-layout-designer`), optional | Record forms and the AI functions explorer. Without it, EBX's default forms are used and the perspective opens on the Functions table. |

## 2. Install

Step by step: [INSTALL.md](INSTALL.md).

1. Copy `ebx-ai-functions.war` into Tomcat's `webapps` folder.
2. Optional: put the OpenAI key in `<EBX home>/openai-license.txt` (or name another file in the library's Settings).
3. Development mode: nothing else (Tomcat deploys the war into the running EBX). Production mode: restart EBX.

Uninstall: **Settings › Remove from this server**, then delete the war ([INSTALL.md](INSTALL.md#uninstall)).

At startup the module creates, and on later starts completes without overwriting what users changed:

| Created | Where |
|---|---|
| Dataspace **AI Functions** (`AIFunctions`, child of the reference dataspace) | `-Debx.aifunctions.dataspace=<key>` to rename. |
| Dataset **AI Function Library** | The functions, their inputs and outputs, tests, the tables they are used on, test runs and results. |
| Dataset **AI Function Demo** | Organizations, Items, Persons, Notes with sample rows; every function installed on them. |
| Record forms and the **AI functions** explorer | In the Layout Designer, rows labelled `(ebx-ai-functions rN)`; replaced only by a newer revision of the module, and never when an administrator renamed them. |
| Perspective **AI Functions** | Created once; never changed afterwards, except that a menu entry added by a later version (Documentation in 1.0.0, Remove from this server in 1.1.0) is appended to the last section. `-Debx.aifunctions.perspective=false` turns it off. |
| Dataspace and dataset permissions | See section 4. |

## 3. Configuration

| Setting | Default | Effect |
|---|---|---|
| Library › Settings › OpenAI key file | `<EBX home>/openai-license.txt`, else `<EBX home>/ai-functions/openai.key` | The key used by the tests; read at each run, never stored or shown. |
| Library › Settings › OpenAI address | `https://api.openai.com/v1` | Another OpenAI-compatible address. |
| Library › Settings › Default test model | `gpt-6.1-terra` | Offered first by Test the function, next to the models of the AI Assistant administration that OpenAI still serves. A retired model set here (gpt-5, gpt-5-mini, gpt-5-nano) is replaced by OpenAI's recommended one. |
| Library › Settings › Time limit per test | 120 s | |
| `-Debx.aifunctions.editors=Steward,OtherRole` | `Steward` | The roles that may change the library, besides administrators. |
| `-Debx.aifunctions.grantDataspace=false` | `true` | Do not add the dataspace and dataset permissions of section 4. |
| `-Debx.aifunctions.perspective=false` | `true` | Do not create the perspective. |
| `-Debx.aifunctions.dataspace=<key>` | `AIFunctions` | Key of the dataspace. |

**AI models.** The functions installed on tables (and the demo) use the models of **Administration › AI Assistants administration**,
by their number. OpenAI retired `gpt-5` and `gpt-5-mini` on December 11, 2026 and `gpt-4o` follows on January 14, 2027; its listed
replacements are `gpt-6.2-sol`, `gpt-6.1-terra` and `gpt-6-luna`. To use a model EBX does not list: open the model's row, choose
**LLM type › [custom]**, **Save**, type the model's name in **LLM custom type**, **Save**, then **Test LLM configuration**. Changing the
model of an existing row keeps every function that uses that row working, with no change to the data models.

## 4. Permissions

Everything a user does in the module runs with that user's EBX session and permissions.

- **Dataspace**: at startup the module adds, in EBX's dataspace permissions (Dataspace › Actions › Permissions, technical dataset
  `ebx-dataSpaces`), a row for each profile of the perspective that has none: access *Write*, no creating, merging, closing or importing
  dataspaces, export for the editor roles only. An existing row is never changed. Without these rows the perspective would show an empty
  menu to non-administrators.
- **Datasets**: on ON EBX a profile with no rule on a dataset cannot open it, even with access to the dataspace. At startup the module
  adds, in each dataset's permissions (Dataset › Actions › Permissions), a rule for each profile of the perspective that has none:
  AI Function Library read-write for the editor roles and read-only for the others, AI Function Demo read-write for all. An existing
  rule is never changed. EBX has no public API for these rules: the module calls `AdaptationBridge.getInstanceAccessRights`, the
  method EBX's migration toolkit uses, by reflection; on an EBX without it the log says so and the rules are set by hand.
- **Library**: a rule declared in the library's data model gives read-write to administrators and editor roles, read-only to everyone
  else. Read-only users browse, run tests (the module records the runs itself) and see how a function would be used on a table, with a
  note that a Data Steward or an administrator adds it.
- **Installing on a table**: on a data model built in EBX, the data-model tools run with the user's rights (publishing needs the right
  to publish that model); on a data model that is a file of a module, administrators only.
- **Removing the module** (Settings › Remove from this server): administrators only, checked when the page opens and again on the
  server when the button is clicked.

## 5. Installing on a data model that is a file of a module

Review and install writes `<Model>_@assistant.xml` next to the model's XSD (its own block between two comment markers; other functions of
the file are kept, and a function of the same name on the same table without markers is replaced in place), after a backup:

- `<EBX home>/ai-functions/backups/<module>/<file>.original` the state before the module first touched the file (or `.original-absent`
  when the file did not exist), plus a timestamped copy before each change;
- one line per change in `<EBX home>/ai-functions/changes.log`.

In development mode (`backend.mode=development`), EBX reloads the changed data models at once (the same as *Refresh updated data models*)
and the page says "Installed and active". In production mode the change takes effect at the next restart, and the page says so.

## 6. Diagnosis

| Symptom | Cause, fix |
|---|---|
| The perspective's menu is empty for a user | The user may not open the AI Functions dataspace: check its permissions (section 4) and that the user's profile is one of the perspective's. |
| A function does not appear on a record | The record must have every field the function reads filled in; on a module model in production mode, restart EBX. |
| Test runs fail with "no key" | The key file of the library's Settings is missing or empty. |
| A suggestion is empty | The AI could not answer for that record; its explanation says why. Saving an empty suggestion clears the field: revert it. |
| Tests fail with "HTTP 404 … has been deprecated" | The test model was retired by OpenAI: set a current one in the library's Settings, or change the model in the AI Assistant administration. |
| Log | `<EBX home>/ai-functions/ai-functions.log` (start, pack, forms, perspective, permissions, test runs, removal); the same lines in `ebxLog/kernel.log`, starting with `[ai-functions]`. Changes to data model files: `<EBX home>/ai-functions/changes.log`. |

## 7. Known limits

- The AI Assistant runs a function only when every field it reads is filled in. An optional input is therefore used only when the table
  has a field for it (it is left out of the function otherwise); on a table that has the field, it must be filled in for the function
  to run.
- An empty suggestion on a mapped field clears that field if the user saves it: identifiers that must never be overwritten (the LEI) are
  shown as explanations only.
- The library's own screens (Test, Use on a table, Review and install, Remove from this server) are in English; data models, forms, explorer, perspective and
  user guide are in English and French.
