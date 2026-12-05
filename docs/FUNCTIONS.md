# The functions

Generated from the function pack by tools/build_guide.py; do not edit by hand.

Every function reads only the fields it cannot work without (the AI Assistant runs a function only when all of them are filled), names each field it fills in its instructions, and comes with four to six tests.

## Standardize

| # | Function | Reads | Fills in | Explains (not saved) | Tests |
|---|---|---|---|---|---|
| 2 | **Complete and standardize a postal address** — Completes a postal address (postal code, state or region, country) and writes it in the local postal format. Requires the street and the city. | street, city | street, city, postalCode, stateRegion, addressCountry | addressNotes | 5 |
| 3 | **Standardize an email address** — Cleans an email address: trims it, lower-cases it, fixes obvious typos in common domains. Requires the email address. | email | email | emailNotes | 5 |
| 4 | **Standardize a phone number (E.164)** — Formats a phone number in the international E.164 format, using the country when the number has no international prefix. Requires the phone number and the country. | phone, addressCountry | phone | phoneNotes | 5 |
| 5 | **Standardize a legal name** — Writes the official legal name of an organization, with its legal form spelled the usual way (Inc., GmbH, S.A.). Requires the name. | name | legalName | legalNameNotes | 5 |
| 6 | **Resolve a country** — Turns a country written in any language or form (Deutschland, U.K., Ivory Coast) into its ISO 3166 code and English name. | country | countryCode, countryLabel | — | 5 |
| 10 | **Split and format a person name** — Splits a full name into title, first name and last name, with the usual capitalization. Requires the full name. | fullName | title, firstName, lastName | nameNotes | 4 |
| 11 | **Standardize a job title** — Writes a job title in a standard form and gives its job function and seniority level. Requires the job title. | jobTitleInput | jobTitle, jobFunction, seniority | titleNotes | 4 |
| 12 | **Normalize a date** — Turns a date written in any format or language into an ISO 8601 date (YYYY-MM-DD). Requires the date as entered. | dateInput | isoDate | dateNotes | 4 |
| 13 | **Resolve a currency** — Turns a currency written as a symbol, a name or a code into its ISO 4217 code. Requires the currency as entered. | currencyInput | currencyCode | currencyNotes | 4 |
| 14 | **Normalize a measurement** — Splits a measurement written as free text (5 lbs, 2,5 kg, 12 inch) into a value and a unit, converted to metric units. Requires the measurement as entered. | measurementInput | measureValue, measureUnit | measureNotes | 4 |

## Validate

| # | Function | Reads | Fills in | Explains (not saved) | Tests |
|---|---|---|---|---|---|
| 15 | **Check a tax identification number** — Checks the format of a tax or VAT identification number for its country and writes it in its standard form. Format check only: it does not query a tax registry. Requires the number and the country. | taxId, country | taxIdNormalized, taxIdValid | taxIdNotes | 4 |
| 16 | **Check a bank account number (IBAN)** — Checks an IBAN (country code, length and check digits) and writes it in its standard electronic form. Requires the IBAN. | iban | ibanNormalized, ibanValid | ibanNotes | 4 |

## Enrich

| # | Function | Reads | Fills in | Explains (not saved) | Tests |
|---|---|---|---|---|---|
| 1 | **Enrich an organization profile** — Suggests a short description and the main activity of any organization (company, supplier, customer, legal entity) from its name and country, and points to its Legal Entity Identifier (LEI) to check in GLEIF. The LEI is shown, never written into the record. | name, country | description, activitySector | descriptionSource, leiFound, leiSource | 6 |

## Classify

| # | Function | Reads | Fills in | Explains (not saved) | Tests |
|---|---|---|---|---|---|
| 9 | **Classify a product or service (GS1 GPC and UNSPSC)** — Suggests the GS1 Global Product Classification brick and the UNSPSC commodity of a product, with codes and labels. Requires the name and the description. | name, rawDescription | gs1BrickCode, gs1BrickLabel, unspscCode, unspscLabel | classificationNotes | 5 |
| 17 | **Classify an organization by industry (NAICS and NACE)** — Suggests the NAICS 2022 code and the NACE Rev. 2 code of an organization from its name and description. Requires both. | name, description | naicsCode, naicsLabel, naceCode | industryNotes | 4 |
| 18 | **Detect the language of a text** — Detects the language of a text and gives its ISO 639-1 code and English name. Requires the text. | text | languageCode, languageName | — | 4 |
| 19 | **Classify the sentiment and topic of a comment** — Reads a customer or user comment and gives its sentiment and main topic. Requires the comment. | text | sentiment, topic | sentimentNotes | 4 |
| 20 | **Suggest keywords** — Suggests up to five keywords (tags) for search and filtering from a name and a description. Requires both. | name, description | tags | — | 4 |

## Extract

| # | Function | Reads | Fills in | Explains (not saved) | Tests |
|---|---|---|---|---|---|
| 23 | **Extract product attributes** — Reads a free-text description and fills in the color, the material and the dimensions. Requires the description. | description | color, material, dimensions | — | 4 |
| 24 | **Extract contact details from a text** — Reads a text such as an email signature and fills in the person name, email, phone and organization. Requires the text. | text | contactName, contactEmail, contactPhone, contactOrganization | — | 4 |
| 25 | **Split an address written on one line** — Splits an address written on one line into street, postal code, city and country. Requires the address line. | addressLine | street, postalCode, city, addressCountry | — | 4 |

## Write

| # | Function | Reads | Fills in | Explains (not saved) | Tests |
|---|---|---|---|---|---|
| 7 | **Improve a description** — Writes a clear, factual description of any record (a product, a company, a supplier, a legal entity...) from its name and its current description. Requires both. | name, rawDescription | marketingDescription | — | 5 |
| 21 | **Summarize a text** — Writes a summary of a long text in at most 30 words. Requires the text. | text | summary | — | 4 |
| 22 | **Write a short title** — Writes a short, clear title (at most 60 characters) for an item from its description, for lists and search results. Requires the description. | description | shortTitle | — | 4 |

## Translate

| # | Function | Reads | Fills in | Explains (not saved) | Tests |
|---|---|---|---|---|---|
| 8 | **Translate a text** — Translates a text into a target language (fr-FR, de-DE...), keeping names, model numbers and units. Requires the text and the target language. | description, targetLocale | translatedDescription | — | 5 |

## Data quality

| # | Function | Reads | Fills in | Explains (not saved) | Tests |
|---|---|---|---|---|---|
| 26 | **Correct spelling and capitalization** — Corrects the spelling, capitalization and punctuation of a text without changing its meaning or language. Requires the text. | text | correctedText | correctionNotes | 4 |
| 27 | **Find personal data in a text** — Tells whether a text contains personal data (names, contact details, identifiers, health or financial data) and which kinds. Requires the text. | text | containsPersonalData, personalDataTypes | privacyNotes | 4 |
