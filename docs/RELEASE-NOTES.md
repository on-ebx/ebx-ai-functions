# Release notes

## 1.0.0 (2026-12-05)

First public release.

**Functions**: 27 generic functions in eight groups (pack `core` 2.1.3, 118 tests):

| Group | Functions |
|---|---|
| Standardize | postal address, email, phone (E.164), legal name, country, person name, job title, date, currency, measurement |
| Validate | tax identification number (format), IBAN |
| Enrich | organization profile (description, activity, LEI to check in GLEIF) |
| Classify | product or service (GS1 GPC, UNSPSC), industry (NAICS, NACE), language, sentiment and topic, keywords |
| Extract | product attributes, contact details from a text, address written on one line |
| Write | improved description, summary, short title |
| Translate | text |
| Data quality | spelling and capitalization, personal data in a text |

**Tested** on ON EBX 6.3.0-gp with OpenAI models: every function passes all its tests on GPT-5 mini, except *Enrich an organization
profile*, which needs GPT-5 (6 of 6; GPT-5 mini does not recognize holding companies reliably).

**Screens**: AI Functions perspective with the AI functions explorer (Layout Designer), Test the function (live progress, runs per AI
model), Use on a table (three steps), Review and install (Data Model Assistant models and module models, one-click activation in
development mode), Documentation (user guide, English and French).

**Permissions**: dataspace and datasets opened to the perspective's profiles at startup, no manual step; library read-only except for administrators and Data
Stewards; module data models changed by administrators only.

**Packaging**: one war in `webapps`, installed in three steps ([INSTALL.md](INSTALL.md)); Jackson 2.18.12 embedded and pinned.
