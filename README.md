# ON EBX AI Functions

Custom module for ON EBX (`ebx-ai-functions`, package `com.on.ebx.aifunctions`): a library of **27 tested AI functions** for the
EBX AI Assistant, and the screens to test them and put them on any of your tables.

In ON EBX 6.3 the AI Assistant is a framework: a table can offer *assistance functions* (fields read, fields suggested, instructions,
AI model), and a user runs them from a record, reviews the suggestions, then saves or reverts them. EBX ships no functions. This module
ships them, generic (not tied to one data model), each with four to six tests, and lets business users find, test and use them
without editing a data model by hand.

It ships with no EBX distribution and is bespoke code, not an editor product.

Users: the user guide is in the module (perspective **AI Functions** › Settings › Documentation) and in the release package
([English](ebx-ai-functions/src/main/webapp/www/help/user-guide.html), [français](ebx-ai-functions/src/main/webapp/www/help/user-guide-fr.html)).
Operators: [docs/INSTALL.md](docs/INSTALL.md), [docs/OPERATIONS.md](docs/OPERATIONS.md) (configuration, permissions, diagnosis), [docs/UPGRADE.md](docs/UPGRADE.md)
(upgrade and rollback), [docs/RELEASE-NOTES.md](docs/RELEASE-NOTES.md). The functions: [docs/FUNCTIONS.md](docs/FUNCTIONS.md).

## Install in three steps

1. Download **`ebx-ai-functions.war`** from the [latest release](https://github.com/on-ebx/ebx-ai-functions/releases/latest).
2. Copy it into Tomcat's `webapps` folder (keep the name). EBX deploys it; in production mode, restart EBX once.
3. To run the tests, put your OpenAI key in `<EBX home>/openai-license.txt`.

Then open the **AI Functions** perspective. The dataspace, datasets, demo data, forms, explorer, perspective and permissions are set up
by the module: no manual step. Details, checks and options: [docs/INSTALL.md](docs/INSTALL.md).

## Status (version 1.0.0, 2026-12-05)

First public release. Measured on ON EBX 6.3.0-gp (FastTrack workspace, OpenAI GPT-5 mini and GPT-5): every function passes all its
tests on its recommended model.

## What it does

| | |
|---|---|
| **AI Functions perspective** | For administrators, Data Stewards, Business Users and Requesters. Its first page is an explorer of the functions (built with the Layout Designer when it is installed): search, filters, tiles, one card per function with *Test* and *Use on a table*. |
| **Test the function** | Runs a function's tests on any AI model configured in the AI Assistant administration; live progress, failed tests first, earlier runs kept for comparison. |
| **Use on a table** | Three steps: choose the table, check the fields (matched by name), review and install. Data models built in EBX (Data Model Assistant) are updated with EBX's own data-model tools, under the user's rights; data models that are files of a module get their `_@assistant.xml`, with a backup, by an administrator only, and are reloaded at once in development mode. |
| **Demo data** | Organizations, Items, Persons and Notes with sample values and every function already installed, to try them before using them on real data. |
| **French** | Data models, forms, explorer, perspective and user guide in English and French. |

## Permissions

Everything follows EBX permissions. At startup the module opens the AI Functions dataspace and its two datasets to the perspective's
profiles (EBX permission rules, added only when missing; no manual step). Only administrators and Data Stewards change the library (a rule in the
library's data model; other roles with `-Debx.aifunctions.editors`); everyone else reads it, runs tests and tries the functions on the
demo data. Only administrators change data models that are files of a module. Details in [docs/OPERATIONS.md](docs/OPERATIONS.md).

## Layout

```
ebx-ai-functions/                  the EBX module
  build.sh                         compiles and builds dist/ebx-ai-functions.war (EBX_LIB_DIR)
  src/main/java/com/on/ebx/aifunctions/   registration, installers, services (Test, Use on a table, Review and install, Documentation), evaluator
  src/main/resources/.../pack/pack-v1.json   the function pack: functions, instructions, inputs, outputs, tests, demo rows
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
[issue](https://github.com/on-ebx/ebx-ai-functions/issues) with the log `ebxLog/ebx-ai-functions.log`.

## Licence

Apache License 2.0 (see LICENSE and NOTICE). Third-party components: THIRD-PARTY-NOTICES.md.
