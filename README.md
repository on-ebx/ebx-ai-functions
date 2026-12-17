# ON EBX AI Functions

Custom module for ON EBX (`ebx-ai-functions`, package `com.on.ebx.aifunctions`): a library of **27 tested AI functions** for the
EBX AI Assistant, and the screens to test them and put them on any of your tables.

In ON EBX 6.3 the AI Assistant is a framework: a table can offer *assistance functions* (fields read, fields suggested, instructions,
AI model), and a user runs them from a record, reviews the suggestions, then saves or reverts them. EBX ships no functions. This module
ships them, generic (not tied to one data model), each with four to eight tests, and lets business users find, test and use them
without editing a data model by hand.

It ships with no EBX distribution and is bespoke code, not an editor product.

## Install: one file

1. Download **`ebx-ai-functions.war`** from the [latest release](https://github.com/on-ebx/ebx-ai-functions/releases/latest).
2. Copy it into Tomcat's `webapps` folder, keeping its name. In development mode EBX sets the module up within seconds; in production
   mode, restart EBX once.
3. Only to run the tests: put your OpenAI key in `<EBX home>/openai-license.txt` (FastTrack already has this file).

Then open the **AI Functions** perspective. The dataspace, the library, the demo data, the forms, the explorer, the perspective and the
permissions are set up by the module: there is nothing else to do. Checks and options: [docs/INSTALL.md](docs/INSTALL.md).

## Uninstall: two steps

1. As an administrator, open **AI Functions › Settings › Remove from this server** and click **Remove AI Functions from this server**.
2. Delete `ebx-ai-functions.war` from Tomcat's `webapps` folder (production mode: restart EBX).

Step 1 removes what the module set up: the AI Functions dataspace (library, tests, test runs, demo data), the perspective, the module's
forms and explorer, and its access rows. **Functions already installed on your tables stay and keep working**: they are standard AI
Assistant functions of those data models. Details: [docs/INSTALL.md](docs/INSTALL.md#uninstall).

## Upgrade

Replace `webapps/ebx-ai-functions.war` with the new one (production mode: restart EBX). The library is upgraded at startup and your own
tests, test runs and uses on tables are kept. Details and rollback: [docs/UPGRADE.md](docs/UPGRADE.md).

## Status (version 1.1.2, 2026-12-17)

Measured on ON EBX 6.3.0-gp (FastTrack workspace) with OpenAI **GPT-6.1 Terra**: all 27 functions pass all their tests (132 tests).
OpenAI retired GPT-5 and GPT-5 mini on December 11, 2026, and shuts down GPT-4o on January 14, 2027: if your AI Assistant administration still uses them, choose a current model
there (see [docs/OPERATIONS.md](docs/OPERATIONS.md#3-configuration)). What changed: [docs/RELEASE-NOTES.md](docs/RELEASE-NOTES.md).

## What it does

| | |
|---|---|
| **AI Functions perspective** | For administrators, Data Stewards, Business Users and Requesters. Its first page is an explorer of the functions (built with the Layout Designer when it is installed): search, filters, tiles, one card per function with *Test* and *Use on a table*. |
| **Test the function** | Runs a function's tests on an AI model (live progress, failed tests first, earlier runs kept for comparison). **Try it with your own values** asks the AI once without saving anything; Data Stewards can keep the answer as a new test. |
| **Use on a table** | Three steps: choose the table, check the fields (matched by name; optional ones can be left out), review and install. Data models built in EBX (Data Model Assistant) are updated with EBX's own data-model tools, under the user's rights; data models that are files of a module get their `_@assistant.xml`, with a backup, by an administrator only. |
| **Download a package** | When a data model must not be changed from the screen (SaaS, read-only module, change process): a zip of the model's files with the function added, for the data model administrator to import and publish. Nothing changes on the server. |
| **Demo data** | Organizations, Items, Persons and Notes with sample values and every function already installed, to try them before using them on real data. |
| **Remove from this server** | The first of the two uninstall steps (administrators). |
| **French** | Data models, forms, explorer, perspective and user guide in English and French. |

## Documentation

- Users: the user guide is in the module (**AI Functions › Settings › Documentation**) and in the release package
  ([English](ebx-ai-functions/src/main/webapp/www/help/user-guide.html), [français](ebx-ai-functions/src/main/webapp/www/help/user-guide-fr.html)).
- Operators: [INSTALL](docs/INSTALL.md) (install, check, uninstall), [OPERATIONS](docs/OPERATIONS.md) (configuration, permissions,
  logs, diagnosis), [UPGRADE](docs/UPGRADE.md) (upgrade and rollback), [RELEASE-NOTES](docs/RELEASE-NOTES.md).
- The functions, their inputs, outputs and tests: [docs/FUNCTIONS.md](docs/FUNCTIONS.md).

## Permissions

Everything follows EBX permissions. At startup the module opens the AI Functions dataspace and its two datasets to the perspective's
profiles (EBX permission rules, added only when missing; no manual step). Only administrators and Data Stewards change the library (a rule in the
library's data model; other roles with `-Debx.aifunctions.editors`); everyone else reads it, runs tests and tries the functions on the
demo data. Only administrators change data models that are files of a module, and only administrators can remove the module. Details in
[docs/OPERATIONS.md](docs/OPERATIONS.md).

## Layout

```
ebx-ai-functions/                  the EBX module
  build.sh                         compiles and builds dist/ebx-ai-functions.war (EBX_LIB_DIR)
  src/main/java/com/on/ebx/aifunctions/   registration, installers, services (Test, Use on a table, Review and install, Documentation,
                                   Remove from this server), evaluator, package builder
  src/main/resources/.../pack/pack-v1.json   the function pack: functions, instructions, inputs, outputs, settings, tests, demo rows
  src/main/resources/.../layouts/  record forms and the explorer for the Layout Designer
  src/main/webapp/WEB-INF/ebx/schemas/   AIFunctionLibrary.xsd, AIFunctionDemo.xsd, AIFunctionDemo_@assistant.xml (generated)
  src/main/webapp/www/             user guide and icons
docs/                              INSTALL, OPERATIONS, UPGRADE, RELEASE-NOTES, FUNCTIONS (generated)
tools/
  build_model.py, labels_fr.py     the data models and forms, as Python (English and French labels); regenerate the generated files
  build_guide.py                   the user guide and docs/FUNCTIONS.md, from the pack
  check_pack.py                    the rules every function must follow
  jackson_jars.sh                  the three pinned Jackson jars the war embeds (tools/embedded-jars.sha256)
  test_local.sh                    pack rules + generated files up to date + compile
  package.sh                       the release: ebx-ai-functions.war, the zip (war, user guide, docs, notices) and SHA256SUMS
```

## Build and test

```bash
EBX_LIB_DIR=<server lib folder of an ON EBX 6.3 server> tools/test_local.sh
EBX_LIB_DIR=<...> tools/package.sh
```

The war embeds Jackson 2.18.12 (Apache License 2.0), pinned by SHA-256, because a standard ON EBX server has none in its lib folder.
`tools/jackson_jars.sh` takes the jars from `JACKSON_JAR_DIR`, the on-ebx jar store (`~/.local/share/on-ebx-jars/maven`) or Maven Central.

## Maintainer

[Bala Kandhan](https://github.com/BalaKandhan), ON EBX. Questions and problems: open an
[issue](https://github.com/on-ebx/ebx-ai-functions/issues) with `<EBX home>/ai-functions/ai-functions.log`.

## Licence

Apache License 2.0 (see LICENSE and NOTICE). Third-party components: THIRD-PARTY-NOTICES.md.
