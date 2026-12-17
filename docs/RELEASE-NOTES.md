# Release notes

## 1.1.2 (2026-12-17)

- **Settings follow the AI models in service.** When the default test model in *Settings* is one OpenAI has shut down (gpt-5-mini,
  gpt-5, gpt-5-nano), the module replaces it at start with its successor (GPT-6.1 Terra, GPT-6.2 Sol, GPT-6 Luna) and logs it.
  Before, Settings kept showing the old name although tests already ran on the successor.
- **The test page matches your profile.** A profile that may run tests but not add them (Business User, Requester) no longer sees
  "Add more tests" or "write a test yourself"; *Try it with your own values* still works for every profile.
- **The default test model is the main button again** on the test page and first in *Try it with your own values*; the other models
  follow, fastest first. With GPT-6 Luna configured, Luna had become the main button.
- Upgrade: replace the war. No change to the functions (pack `core` 2.2.6, 132 tests).

## 1.1.1 (2026-12-17)

- **Street number in its own field.** Many tables keep the street number apart from the street (FastTrack's Companies: Number,
  Street). *Complete and standardize a postal address* now reads and fills an optional **Street number** (the number stays in its
  field and Address line 1 holds the street alone), and *Split an address written on one line* fills it when the table has one.
  Before, the number was not given to the AI on such tables. Pack `core` 2.2.6, 132 tests; tested on GPT-6.1 Terra (9 of 9 and 5 of 5)
  and on the Companies table in the AI Assistant.
- **Review and install names what the table does not use**: under *The AI reads* and *It suggests*, the optional values with no field
  on the table are listed ("Optional, not used on this table: Address line 2, Address line 3, State or region"), so the function on the
  table no longer looks incomplete next to the Test screen, which shows every value the function knows.
- Upgrade: replace the war. Uses on tables show "changed since installed": open them in *Use on a table* to choose a field for the new
  value (proposed automatically, for example Address › Number), then **Update**.

## 1.1.0 (2026-12-16)

**Install and uninstall**
- Uninstall in two steps: **Settings › Remove from this server** (administrators) removes the AI Functions dataspace, the perspective,
  the module's forms and explorer and its access rows; then delete the war. Functions installed on tables stay and keep working (in
  module data models, only the module's two comment lines around each are taken out).
- In development mode, copying the war into a running EBX sets the module up in seconds, with no restart (checked: install, remove,
  install again).
- The module's log is now `<EBX home>/ai-functions/ai-functions.log`, with the same lines in `kernel.log`. Before, a standard
  `ebx.properties` (module categories at FATAL) hid them.

**Functions** (pack `core` 2.2.4, 131 tests), after a functional review of all 27:
- Optional inputs and outputs, used only when the table has a field for them (10 functions): *Complete and standardize a postal address*
  now reads and fills address lines 1 to 3, postal code, city, state or region and country, with only line 1 required; *Split an address
  written on one line* fills line 2, state or region and country when the table has them; country on legal name, date, currency and
  industry; title, middle name and suffix on person name; NAICS and NACE labels on industry; the record's name on short title; a
  per-record target language on *Translate a text*.
- Settings chosen per table: target units on *Normalize a measurement* (metric by default), default target language on *Translate a
  text*.
- IBAN check digits computed rather than guessed; address answers keep each value in its own field; *Split an address* now gives the
  country when the city and postal code leave no doubt.

**Screens**
- **Test the function**: *Try it with your own values* (nothing saved), *Save as a test* and *Write a test yourself* for Data Stewards
  and administrators, *Add more tests* and *Review the tests* links.
- **Function page**: says the function is generic, marks each input and output Required or Optional, explains that the fields are chosen
  per table.
- **Use on a table / Review and install**: second option **Download a package for the data model administrator** (Data Model Assistant:
  the model's own export with the function added, to import and publish; module: the model's files with the AI Assistant file updated,
  and a README). Nothing changes on the server. Install is greyed out when a module's files cannot be written (packaged module, SaaS).
- A function found on a table under the same name, without the module's markers, is replaced in place (same number) instead of being
  added a second time.

**AI models**
- OpenAI retired GPT-5 and GPT-5 mini on December 11, 2026. The default test model is now **GPT-6.1 Terra**; Test the function always
  offers it and hides retired models; Use on a table proposes a current model and labels retired ones; a retired default test model in
  the Settings is replaced by OpenAI's recommended one.
- Models entered as **[custom]** in the AI Assistant administration (needed for models EBX 6.3.0 does not list) are recognized.

**Fixes**
- An administrator who also had the Business User or Requester role got read-only access to the library (1.0.1, not released
  separately): administrators now get their own read-write rule on both datasets.
- `docs/FUNCTIONS.md` generation failed on functions with optional outputs.

**Tested** on ON EBX 6.3.0-gp (FastTrack workspace, development mode) with OpenAI GPT-6.1 Terra: 27 of 27 functions pass all their tests
(131 tests). Functions run in the AI Assistant with GPT-6.2 Sol and GPT-6.1 Terra configured as [custom] models. Checked end to end:
fresh install of the war into a running EBX, upgrade from 1.1.0 pre-releases (pack 2.2.3 to 2.2.4, 27 functions upgraded),
Use on a table on a module model (Companies) and a Data Model Assistant model (BurgerProducts) with install, update, remove and
package download, Try your own values and Save as a test, the uninstall page, and install again.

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
