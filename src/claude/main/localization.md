# Localization & internationalization (i18n / l10n)

The app targets many countries and languages. Internationalization is an architectural requirement. Every layer (UI,
input, calculations, storage, export, sharing, legal texts, store listing) must be locale-safe from the first commit.

- **Internationalization (i18n)** is the engineering work that makes the app *able* to support any language and
  region without code changes: no text in code, locale-aware formatting and parsing, RTL layouts, plural rules, stable
  keys for stored data. It is done once, in code, and is the developers' and Claude Code's job (sections 1, 3, 5, 6).
- **Localization (l10n)** is the content work for one specific language or region: translated strings, legal texts,
  store listing, and checking the result. It is repeated per language, mostly by translators (sections 4, 8–10).
- Both are split between **common** content (master) and **domain** content (each domain branch). They live in
  separate folders, and strings are split by topic, one file per topic (section 4).

## 1. Core principle: separate data from presentation
- **Store canonically, display locally.**
  - Storage, calculations and machine-readable exports use locale-independent formats:
    - numbers as `BigDecimal` / minor units
    - dates as `LocalDate` / UTC `Instant`
    - currencies as ISO 4217 codes
    - choice values as stable IDs
    - user-entered text in Unicode NFC (`java.text.Normalizer`, `Form.NFC`), normalized on save; decoded `QR`
      and `BARCODE` text is kept exactly as read (`features/scanned-codes.md`, *Stored value*)
  - Locale formatting happens **only** at the UI and human-readable export boundary.
- **Never translate user-entered data.** Only app-provided text is localized.
- Choice and enum values are stored as **stable keys** (e.g., `category.fuel`), never as translated labels. Changing the
  language must not change stored data or break filters.
- Use `Locale.ROOT` for everything machine-facing: file names, keys, `lowercase()`/`uppercase()` on identifiers, log
  tags, number-to-string for storage. This avoids known bugs such as the Turkish dotless-i and native digits in file names.

## 2. Supported languages
- English (`values/`) is the source and fallback language.
- **Target languages (MUST):** the app, in every domain, is built **only** for the languages below. Additions in a
  domain branch are not planned (at most very rare, and then master work, see *Common languages*). Develop, translate
  and test only for these languages; a language that is not listed (e.g., German or Russian) is never targeted,
  translated, used as an example or tested. Together with the Latin variants below they make **149 language
  choices**: 126 languages, 22 Latin transcriptions and Amazigh in Latin script.

  | Language | Tag | Script | Translation wording |
  |---|---|---|---|
  | English | `en` | Latin | as used in South Asia and Africa |
  | French | `fr` | Latin | as used in Africa |
  | Spanish | `es` | Latin | as used in Latin America |
  | Portuguese | `pt` | Latin | as used in Brazil and Africa |
  | Arabic | `ar` | Arabic (RTL) | Modern Standard Arabic only, understood in North Africa, Egypt and Sudan |
  | Amharic | `am` | Ethiopic | |
  | Oromo | `om` | Latin | |
  | Somali | `so` | Latin | |
  | Malagasy | `mg` | Latin | |
  | Swahili | `sw` | Latin | |
  | Lingala | `ln` | Latin | |
  | Turkish | `tr` | Latin | |
  | Punjabi | `pa` | Gurmukhi only | |
  | Urdu | `ur` | Arabic (RTL) | |
  | Hindi | `hi` | Devanagari | |
  | Marathi | `mr` | Devanagari | |
  | Telugu | `te` | Telugu | |
  | Tamil | `ta` | Tamil | |
  | Bengali | `bn` | Bengali | |
  | Gujarati | `gu` | Gujarati | |
  | Kannada | `kn` | Kannada | |
  | Odia | `or` | Odia | |
  | Malayalam | `ml` | Malayalam | |
  | Sinhala | `si` | Sinhala | |
  | Chinese | `zh-Hans` | Han (Simplified only) | |
  | Japanese | `ja` | Japanese | |
  | Korean | `ko` | Hangul | |
  | Indonesian | `id` | Latin | |
  | Vietnamese | `vi` | Latin | |
  | Lao | `lo` | Lao | |
  | Khmer | `km` | Khmer | |
  | Thai | `th` | Thai | |
  | Filipino | `fil` | Latin | |
  | Mongolian | `mn` | Cyrillic only (never the traditional Mongolian script) | |
  | Kazakh | `kk` | Cyrillic | |
  | Kyrgyz | `ky` | Cyrillic | |
  | Uzbek | `uz` | Latin | |
  | Tajik | `tg` | Cyrillic | |
  | Dari | `fa-AF` | Arabic (RTL) | |
  | Pashto | `ps` | Arabic (RTL) | |
  | Sindhi | `sd` | Arabic (RTL) | |
  | Maithili | `mai` | Devanagari | |
  | Nepali | `ne` | Devanagari | |
  | Assamese | `as` | Bengali-Assamese | |
  | Kashmiri | `ks` | Perso-Arabic (RTL) | |
  | Balochi | `bal` | Perso-Arabic (RTL) | |
  | Hausa | `ha` | Latin | |
  | Yoruba | `yo` | Latin | |
  | Igbo | `ig` | Latin | |
  | Zulu | `zu` | Latin | |
  | Fula | `ff` | Latin | |
  | Akan | `ak` | Latin | |
  | Bambara | `bm` | Latin | |
  | Wolof | `wo` | Latin | |
  | Tigrinya | `ti` | Ethiopic | |
  | Luganda | `lg` | Latin | |
  | Kituba | `ktu` | Latin | |
  | Xhosa | `xh` | Latin | |
  | Shona | `sn` | Latin | |
  | Chichewa | `ny` | Latin | |
  | Umbundu | `umb` | Latin | |
  | Dinka | `din` | Latin | |
  | Ewe | `ee` | Latin | |
  | Fon | `fon` | Latin | |
  | Kikuyu | `ki` | Latin | |
  | Afar | `aa` | Latin | |
  | Sesotho | `st` | Latin | |
  | Tswana | `tn` | Latin | |
  | Bemba | `bem` | Latin | |
  | Zarma | `dje` | Latin | |
  | Tsonga | `ts` | Latin | |
  | Haitian Creole | `ht` | Latin | |
  | Quechua | `qu` | Latin | |
  | Guarani | `gn` | Latin | |
  | Aymara | `ay` | Latin | |
  | Nahuatl | `nah` | Latin | |
  | Amazigh | `zgh` | Tifinagh, also in Latin script (`zgh-Latn`) | Standard Amazigh |
  | Kinyarwanda | `rw` | Latin | |
  | Kirundi | `rn` | Latin | |
  | Afrikaans | `af` | Latin | |
  | Sepedi | `nso` | Latin | |
  | Tshiluba | `lua` | Latin | |
  | Sango | `sg` | Latin | |
  | Krio | `kri` | Latin | |
  | Malay | `ms` | Latin (Rumi) only, no Jawi | |
  | Javanese | `jv` | Latin | |
  | Sundanese | `su` | Latin | |
  | Cebuano | `ceb` | Latin | |
  | Armenian | `hy` | Armenian | |
  | Georgian | `ka` | Georgian | |
  | Northern Ndebele | `nd` | Latin | |
  | Swati | `ss` | Latin | |
  | Ilocano | `ilo` | Latin | |
  | Hiligaynon | `hil` | Latin | |
  | Waray | `war` | Latin | |
  | Bicolano | `bcl` | Latin | Central Bikol |
  | Kapampangan | `pam` | Latin | |
  | Pangasinan | `pag` | Latin | |
  | Madurese | `mad` | Latin | |
  | Minangkabau | `min` | Latin | |
  | Acehnese | `ace` | Latin | |
  | Balinese | `ban` | Latin | |
  | Banjar | `bjn` | Latin | |
  | Tetum | `tet` | Latin | |
  | Hmong | `mww` | Latin (Romanized Popular Alphabet) | White Hmong (Hmong Daw) |
  | Southern Ndebele | `nr` | Latin | |
  | Venda | `ve` | Latin | |
  | Luo | `luo` | Latin | |
  | Kabyle | `kab` | Latin (Berber Latin alphabet) | |
  | Kikongo | `kg` | Latin | |
  | Ga | `gaa` | Latin | |
  | Tumbuka | `tum` | Latin | |
  | Cape Verdean Creole | `kea` | Latin | |
  | Seychellois Creole | `crs` | Latin | |
  | Cameroonian Pidgin | `wes` | Latin | |
  | Awadhi | `awa` | Devanagari | |
  | Marwari | `mwr` | Devanagari | |
  | Dogri | `doi` | Devanagari | |
  | Konkani | `gom` | Devanagari | |
  | Chhattisgarhi | `hne` | Devanagari | |
  | Magahi | `mag` | Devanagari | |
  | Saraiki | `skr` | Perso-Arabic (RTL) | |
  | Dhivehi | `dv` | Thaana (RTL) | |
  | Mizo | `lus` | Latin | |
  | Tibetan | `bo` | Tibetan | |
  | Cantonese | `yue` | Han (Traditional only) | written Cantonese as used in Hong Kong and Macau |

  - The language is always named and tagged as listed (e.g., "English", `en`), never by region; the regional targeting
    applies only to the wording of translations (vocabulary, spelling and examples familiar in those regions).
  - **Arabic is one option for every Arabic-speaking region.** App texts are written in Modern Standard Arabic,
    which readers in Morocco, Algeria, Egypt, Sudan and the other countries all read, never in a spoken dialect
    (Darija, Egyptian, Sudanese …); there are no dialect variants. Words used only in one dialect are not allowed;
    `ArabicWordingTest` (`dev/testing.md`) fails on known dialect-only words in the Arabic strings.
  - Dari is tagged `fa-AF` (resource folder `values-fa-rAF/`), the tag Android and ICU support for it; it is always
    named Dari.
  - **Latin transcriptions:** Punjabi, Urdu, Hindi, Marathi, Telugu, Tamil, Bengali, Gujarati, Kannada, Odia,
    Malayalam, Sinhala, Pashto, Sindhi, Maithili, Nepali, Assamese, Kashmiri, Balochi, Awadhi, Marwari and Dogri are also offered with all texts transcribed into Latin script, as separate languages with
    the tag `<language>-Latn` (e.g., `hi-Latn`; resource folder `values-b+hi+Latn/`). Their texts use the
    romanization readers of that language commonly write (e.g., Hinglish-style Hindi), not a scholarly transliteration.
    Each is listed next to its language in the language lists (section 3), named "<Language> (Latin)" in Latin script
    (e.g., "Hindi (Latin)"), a name that is the same in every app language.
  - **Amazigh** is offered in its Tifinagh script (`zgh`) and as a separate language in its Latin script (`zgh-Latn`,
    "Amazigh (Latin)"), both standard written forms, not a transcription.
  - The African languages other than Amharic, Tigrinya and Amazigh are used only in Latin script. Tigrinya uses its own
    Ethiopic script, as Amharic does.
  - Cantonese is tagged `yue`, which means Traditional characters in CLDR; it is a language of its own, not a variant
    of Chinese, which stays Simplified only.
  - Konkani, Chhattisgarhi, Magahi, Saraiki, Dhivehi and Tibetan have no Latin variant.
  - **Not checked on a device yet:** whether Android 8 (the oldest supported version) renders Tibetan and Thaana with
    its own fonts.
  - **No planned additions:** every requested language is either a target language or excluded. Mossi (Mooré),
    Makhuwa and Kanuri were requested too and are no longer target languages; Mon and Kurdish were considered and left
    out by the user; Baoulé, Temne, Mende, Susu, Fang, Mooré, Nuer, Makhuwa, Kanuri, Sidamo and Wolaytta were removed
    from the target languages; and on 2026-10-17 further languages were excluded, among them all remaining planned
    additions (`main/rejections.md`).
  - Resource folders: `values-<tag>/`, `values-fa-rAF/` for Dari, BCP-47 folders for three-letter languages
    (`values-b+fil/`, `values-b+umb/` …), `values-b+zh+Hans/` and
    `values-b+<language>+Latn/`; Indonesian uses Android's legacy folder `values-in/`. The build converts the tags
    of `supportedLanguages` into these qualifiers for `localeFilters`.
- **Language catalog (MUST):** the target list as data lives in two bundled JSON files in
  `core/ui/src/main/assets/` (master-owned); no other file (Kotlin constant, build script, `system.db` table) repeats
  their data:
  - `languages.json`, per language choice: its tag, English name and script (ISO 15924 code); the countries (ISO 3166
    codes) where it is used natively (section 3); for a Latin variant, the language it belongs to (`latinOf`) and
    whether it is a transcription or a standard script (Amazigh). A Latin variant has no countries of its own and takes
    those of its language.
  - `language_groups.json`: each language-list group (section 3) by its id, with its member languages. Members are
    languages, never Latin variants; a Latin variant is in the groups of its language. The app maps each group id to
    its localized name; a test checks that the file and the app know the same groups.

  The build reads the tags of `languages.json` to reject a `supportedLanguages` entry that is not a target language
  (`main/branches.md`) and to check that master's template default lists every catalog language. The app reads it
  for the language list (section 3). Adding a target language adds its entry with its countries to `languages.json` and the language to its groups in
  `language_groups.json`.
- `supportedLanguages` (`main/branches.md`) lists the shipped languages: a subset of the target languages that
  contains `en`. Its default in the defaults file is every target language, and the `domain.properties` template
  leaves the key commented out, so a domain app ships every target language unless its `domain.properties` sets a
  smaller list. The build uses it for `localeFilters` / `androidResources.localeFilters` and the generated locale
  config. `domain/` [*Domain lookup*, CLAUDE.md §1] mirrors the domain app's list. If the two differ, stop and ask
  the user which is correct. Master ships every target language, plus pseudolocales in debug.
- **Common languages (master):** the languages the common strings in `core/l10n/` are translated into: every target
  language and Latin transcription above. This list is master-owned.
  - When a domain branch needs a language that is not in this list, its common strings are missing. That is master
    work: tell the user, add the language to the target list in master, and translate the common strings there. The
    branch receives them with the next merge. Never add common translations in a domain branch.
  - A new language also needs its entry in the term check (`features/scanned-codes.md`, *Naming and trademark*);
    without it, `checkTerms` fails for every build that lists the language.
- The architecture MUST support, without code changes:
  - LTR and **RTL** scripts (Arabic, Urdu, Dari, Pashto, Sindhi, Kashmiri, Balochi, Saraiki, Dhivehi)
  - complex scripts (Devanagari, Bengali, Tamil, Sinhala, Thai, Lao, Khmer, Ethiopic, Tibetan, Thaana)
  - CJK
  - rich plural rules (Arabic with all six categories; `many` in French, Spanish and Portuguese)
- Adding a language = adding string files, legal texts and store listing. No Kotlin changes.
  - Common strings: `core/l10n/src/main/res/values-<lang>/` (master-owned, section 4).
  - Domain strings: `domain/<id>/src/main/res/values-<lang>/` (owned by that domain, section 4).
  - A domain app ships a language only when both the common and its domain strings are complete for it.

## 3. App language selection
- **Default:** follow the system locale list.
- **In-app override:** Settings → General → **"App language"** (each language shown in its own name, e.g.,
  "Français", "العربية", plus "System default"; a Latin transcription by its Latin name, section 2).
  - Implement with per-app language preferences: `AppCompatDelegate.setApplicationLocales(LocaleListCompat)`.
  - On Android 13+ this integrates with the system per-app language setting. For older versions, use
    `AppLocalesMetadataHolderService` with `autoStoreLocales=true`.
  - Generate `locales_config.xml` (`androidResources { generateLocaleConfig = true }`) and declare `android:localeConfig`.
  - **No language splits (MUST):** the app bundle is built with language splits off, so every install from Google
    Play carries all shipped languages and any of them can be chosen in the app without a download. The cost is a
    larger install (every shipped language's strings); Play Core's on-demand language download is not used.
  - `MainActivity` is an `AppCompatActivity` with an AppCompat theme, so the per-app locale also applies on Android
    8–12. The shipped languages, their own names and the system-language match are in `AppLanguages` (`:core:ui`).
- **Language list (MUST), in onboarding and Settings alike:** a search field above the groups, then the shipped
  languages in groups. The search matches a language's own name, its name in the app language (the platform's ICU
  language names) and its English name from the language catalog (section 2), following section 5, *Search*, with diacritics folded; while it has text,
  the groups holding matches are shown expanded with only the matching languages, or "Nothing found". Each
  language shows its own name and, below it, its name in the app language when that differs. When the list opens,
  only the groups are shown, collapsed, below a section "Languages of <country>" that lists the shipped languages used
  natively in the user's country by their own names (each Latin transcription after its language), selectable
  directly. **English is always in this section, first** (MUST), whatever the country, also where the language
  catalog does not list English for it. The country is the region of the first system locale that has one, else the SIM's country, else the
  mobile network's. The section is hidden while searching. When no country is known it is still shown, with only
  English, under a heading without a country name (a separate string). The countries of each language
  come from the language catalog (section 2); the country itself is never stored or logged. The groups are sorted alphabetically by their localized names with the collator of the app
  language; tapping a group expands or collapses it. Inside a group the languages are sorted alphabetically by their
  own names (section 2), each Latin transcription right after its language. The group that holds the selected
  language shows that language's name under the group name. A language may be in several groups:

  | Group | Languages |
  |---|---|
  | Africa – European languages | English, French, Portuguese, Afrikaans |
  | Africa – Indigenous languages | Arabic, Amharic, Oromo, Somali, Malagasy, Swahili, Lingala, Hausa, Yoruba, Igbo, Zulu, Fula, Akan, Bambara, Wolof, Tigrinya, Luganda, Kituba, Xhosa, Shona, Chichewa, Umbundu, Dinka, Ewe, Fon, Kikuyu, Afar, Sesotho, Tswana, Bemba, Zarma, Tsonga, Amazigh (both scripts), Kinyarwanda, Kirundi, Afrikaans, Sepedi, Tshiluba, Sango, Krio, Northern Ndebele, Swati, Southern Ndebele, Venda, Luo, Kabyle, Kikongo, Ga, Tumbuka, Cape Verdean Creole, Seychellois Creole, Cameroonian Pidgin |
  | Central Asia | Kazakh, Kyrgyz, Uzbek, Tajik |
  | East Asia | Chinese, Japanese, Korean, Mongolian, Tibetan, Cantonese |
  | Europe | English, French, Spanish, Portuguese |
  | India, Pakistan and neighboring countries | English, Hindi, Urdu, Punjabi, Marathi, Telugu, Tamil, Bengali, Gujarati, Kannada, Odia, Malayalam, Sinhala, Dari, Pashto, Sindhi, Maithili, Nepali, Assamese, Kashmiri, Balochi, Awadhi, Marwari, Dogri, Konkani, Chhattisgarhi, Magahi, Saraiki, Dhivehi, Mizo, Tibetan, and their Latin transcriptions |
  | Latin America | Spanish, Portuguese, Haitian Creole, Quechua, Guarani, Aymara, Nahuatl |
  | Middle East | Arabic, Turkish, Armenian, Georgian |
  | Southeast Asia | Indonesian, Vietnamese, Lao, Khmer, Thai, Filipino, Malay, Javanese, Sundanese, Cebuano, Ilocano, Hiligaynon, Waray, Bicolano, Kapampangan, Pangasinan, Madurese, Minangkabau, Acehnese, Balinese, Banjar, Tetum, Hmong |

  Groups without a shipped language are not shown. Every target language belongs to at least one group (checked by
  `LanguageGroupsTest`). The members of each group are catalog data (`language_groups.json`, section 2) and
  follow this table; the group names are app strings (`strings_languages.xml`).
- The change applies immediately (activity recreation). Unsaved input survives it (drafts, `features/capture.md`).
- **Onboarding language selection (MUST):** the first onboarding screen asks the user to select the app language,
  before the 18+ confirmation and the terms (`main/privacy-legal.md`).
  - The list contains every shipped language, each in its own name, the same as the App language setting.
  - **Preselected:** the system language, i.e. the first language of the system locale list that the app ships
    (matched by language, then region); if none matches, English (the fallback language).
  - Confirming the preselected system language stores **"System default"**, so the app keeps following the system
    locale. Choosing another language stores it as an explicit override. Both write the same App language setting
    (`features/settings.md`) and use the same API as above; the change applies immediately.
  - Shown only during first-launch onboarding, not when updated terms are re-accepted. Later changes are made under
    Settings → General → App language.
- **Formatting locale** is the app language with the region of the **"Region format"** setting (`features/settings.md`):
  by default the region of the first system locale that has one, otherwise the country the user chose. It drives number
  and date formats, sorting and the default phone country. A language the platform has no formats for in that country
  uses the language's general formats (e.g., English in France is not shown with French number formatting).
- **Onboarding country and currency (MUST, decided 2026-12-23):** the second onboarding screen asks for both in
  searchable lists by localized name or code: every ISO 3166-1 country, and the currencies of the Currency setting.
  - Preselected are the system region and its currency. The currency follows the chosen country until the user picks one
    themselves; without a system region, or for a country without a currency, Continue waits for the choice.
  - Confirming the system region stores "System default", like the language; the currency is always stored.

## 4. String resources (MUST)

### 4.1 Where strings live: common vs domain
User-facing text is split into two separate places. Neither ever contains the other's strings.

| Content | Folder | Owner | Used by |
|---|---|---|---|
| **Common strings** | `core/l10n/src/main/res/values[-<lang>]/` | master | `:app`, `:core:*`, `:feature:*` |
| **Domain strings** | `domain/<id>/src/main/res/values[-<lang>]/` | that domain (`main/branches.md`) | the domain module and, through `DomainConfig` resource IDs, the generated UI and exports |

- `:core:l10n` is a resource-only Android library (no Kotlin code) that holds **all** common strings and plurals.
  Every `:core:*` Android module, every `:feature:*` module and `:app` depend on it. They never declare their own
  string resources.
- The domain module holds **all** domain strings: field labels, choice option labels, calculation names, validation
  messages specific to the domain, export column headers and summary labels, domain settings. Common code never
  contains domain words, and a domain never redefines or overrides a common string.
- Master's own sample strings are in `domain/master/src/main/res/`, like any other domain.
- **Only exception: the app name.** It is a brand value: `strings_branding.xml` (key `branding_app_name`) in the
  branding layers (`main/branches.md`, *Branding layers*), with translations if the name is localized.
- Merges from master never touch domain string files, and domain branches never edit `core/l10n/` (`main/branches.md`).
  A common string that a branch needs changed is master work.
- Other localized content has its own folders with the same common/domain split:

| Content | Common (master) | Domain |
|---|---|---|
| Legal texts (section 8) | `legal/<lang>/privacy_policy.md`, `terms_of_use.md` | `legal/<lang>/domain_addendum.md` |
| Store listing (section 9) | – | `store/<lang>/` |
| Glossary (section 10) | `i18n/glossary.md` | `i18n/glossary_domain.md` |

### 4.2 One file per topic
Strings are grouped by topic, and each topic is its own file: `strings_<topic>.xml`. The English source is in
`values/`; each translation has the **same file names** in `values-<lang>/`. Plurals of a topic go in the same file.

Common topics (`core/l10n/src/main/res/values/`):

| File | Contents |
|---|---|
| `strings_common.xml` | Shared actions and words: OK, Cancel, Save, Delete, Retry, Close, Search, Undo; generic busy and progress texts (`features/progress-feedback.md`); the search field and "nothing found" state of selection lists (`features/capture.md`, *Selecting related records*) |
| `strings_home.xml` | Main page: section names (also the titles of the section screens) and the New item button |
| `strings_onboarding.xml` | Language selection, terms acceptance, 18+ confirmation, privacy notice screens |
| `strings_capture.xml` | Camera, photo picker, photo processing, audio recording, picking and playback, microphone permission, QR and barcode reading and their limitations notes, drafts, unsaved-changes dialogs |
| `strings_form.xml` | Generated form UI and common validation messages (required, invalid number, invalid date, invalid phone number, invalid messenger username or link), three-state "Not set", messenger "Phone number / Username" selector |
| `strings_records.xml` | Record list, detail, edit, delete, filters, sorting, empty states |
| `strings_contacts.xml` | Contact list, detail and edit, messenger fields' labels in the contact form, copying from the phone's contacts, related tasks and records, delete warning, contact groups with the labels of the group types (`data/common-db.md`) |
| `strings_tasks.xml` | Task list, detail and edit, severity and type labels, assignee and related contacts, deadline, cost, delete and expiry texts |
| `strings_locations.xml` | Location list and form, coordinates, the choice between a precise and an approximate position, location-access texts |
| `strings_categories.xml` | Category tree, edit, parent selection, item category links, delete warning |
| `strings_calculation.xml` | "Verify results before official use", result errors |
| `strings_export.xml` | Export flow, formats, export password, encryption guidance, "verify results" footer, boolean values (Yes / No / Not set) |
| `strings_sharing.xml` | Share targets, share subject and body, share errors, sharing history |
| `strings_settings.xml` | Settings sections, setting names, values and descriptions |
| `strings_security.xml` | Storage encryption, migration progress, app lock, key-recovery screen |
| `strings_data.xml` | Retention, cleanup interval, backup, restore, delete all, related warnings |
| `strings_errors.xml` | Generic errors: storage full, I/O, unexpected error |
| `strings_about.xml` | About, developer contacts, open-source licenses screen, trademark notices, diagnostics, app version |
| `strings_legal.xml` | UI around legal documents (titles, "Accept", "Updated terms"); not the legal texts themselves |
| `strings_languages.xml` | Language names in their own language (`translatable="false"`) for the App language setting and onboarding |

Domain topics (`domain/<id>/src/main/res/values/`), as far as the domain needs them:

| File | Contents |
|---|---|
| `strings_domain_fields.xml` | Field labels, hints, units |
| `strings_domain_choices.xml` | Labels of choice options (by stable key) |
| `strings_domain_calculations.xml` | Calculation names and descriptions |
| `strings_domain_validation.xml` | Domain-specific validation messages |
| `strings_domain_list.xml` | Sort options and filters of the record list (`features/records.md`) |
| `strings_domain_export.xml` | Export column headers, summary labels, sheet names |
| `strings_domain_settings.xml` | Domain settings (`domain/`) |

- A new topic file is added when a new area needs strings and none of the existing topics fits. Add it to the table
  above (common topics are master work). Do not create a file per screen or per string; do not use a catch-all
  file such as `strings_misc.xml`.
- A string belongs to exactly one topic. If two topics need the same text, use `strings_common.xml` only when the
  meaning is really the same; otherwise define two strings, because translations may differ by context.
- Non-translatable strings stay in their topic file with `translatable="false"`.
- No `strings.xml` without a topic suffix, and no string resources in any other module or folder.

### 4.3 Naming (keys)
Android merges the resources of all modules into one namespace, and a duplicate name silently overrides another.
Names therefore carry the topic as a prefix:
- Common: `<topic>_<element>_<meaning>`, where `<topic>` is the file's topic. Examples: `export_button_send_email`,
  `data_retention_confirm_title`, `common_action_cancel`.
- Domain: `domain_<topic>_<element>_<meaning>`. Examples: `domain_fields_unit_price_label`,
  `domain_choices_category_goods`. The domain convention plugin sets `resourcePrefix = "domain_"`, so lint flags
  domain resources without the prefix.
- Semantic IDs, lowercase with underscores. Change the ID when the meaning changes, so stale translations aren't
  reused.

### 4.4 Rules for every string
- **All** user-facing text is a string resource in one of the two folders above. This includes:
  - notifications, errors, dialogs
  - share subjects/bodies
  - export headers and footers
- **NEVER** hardcode user-facing strings in Kotlin or Compose. Lint `HardcodedText` = error.
- **NEVER build sentences by concatenation.** Use whole-sentence strings with positional placeholders (`%1$s`, `%2$d`).
- **Plurals:** always `<plurals>` (`pluralStringResource` / `getQuantityString`). Never write `if (n == 1)`. For
  complex cases (gender, nested plurals), use ICU `android.icu.text.MessageFormat`.
- Every string has a **translator comment** (context, max length).
- Domain labels in `DomainConfig` are **string resource IDs** from the domain's own files (field labels, calculation
  names, choice options, validation messages, export column headers). Never literal text.
- **Release lint:** `MissingTranslation` and `MissingQuantity` = error. Placeholder count and type mismatches between
  languages = error (custom check or CI script).
- **Checks (`./gradlew checkStringResources`, part of the quick check, `dev/testing.md`):** string resources exist only in
  `core/l10n/`, `domain/<id>/` and the branding layers (`strings_branding.xml`, keys `branding_`); every file is named
  `strings_<topic>.xml` with a listed topic; every key's prefix matches its file's topic; each `values-<lang>/` folder
  has the same set of files as `values/` (not within a single branding layer, which may override single values;
  lint checks the merged result); translations have the same placeholders as the English source. The topic lists are in
  `build-logic/settings-plugin/.../strings/StringResourceLayout.kt`; update them together with the tables above.

## 5. Layout, RTL, text, fonts, sorting
- `android:supportsRtl="true"`. Use **start/end**, never left/right. Compose follows `LocalLayoutDirection`. Do not
  override it except for content that must stay LTR.
- Mirror directional icons (`Icons.AutoMirrored.*`, `autoMirrored = true`). Do not mirror logos, checkmarks, media
  controls or numeric chart axes.
- **Bidi-safe text:** wrap LTR fragments inside RTL text (numbers with units, emails, phone numbers, codes, file names,
  user data of unknown direction) with `BidiFormatter.unicodeWrap()` or Unicode isolates (U+2068…U+2069).
  Fields marked "LTR field" in `main/field-types.md` use `LayoutDirection.Ltr` inside the text field.
- **Text expansion:** plan for +30–50% (Tamil, Malayalam, French, Swahili) and taller glyphs (Thai, Lao, Khmer,
  Sinhala, Devanagari, Arabic).
  No fixed-size text containers. Allow wrapping. Buttons grow vertically. Use `maxLines` + ellipsis only where safe.
- **Fonts:** prefer system fonts. A custom brand font (`BrandConfig`, `main/architecture.md`) MUST fall back correctly for
  every supported script.
- **Sorting:** `android.icu.text.Collator` for the formatting locale. Never raw `String.compareTo` for user-visible lists.
- **Search:** locale case rules, `Normalizer` NFC on the query (stored data is already NFC, section 1). The Turkish
  dotted and dotless I (`İ`, `ı`) fold to `i` like `I`, whatever the language, so a search finds Turkish words typed
  on any keyboard. Optional
  diacritic-insensitive matching (setting), and full-width/half-width folding for CJK. Exception: the record search
  runs in the database and folds case with the root locale's rules (`features/records.md`, *Search, sort and
  filters*).

## 6. Numbers, currency, dates, units
- **Display:**
  - Numbers: ICU `NumberFormat` / `DecimalFormat` with the formatting locale. Respect grouping differences
    (Indian lakh `1,00,000`, French U+202F, Arabic U+066C).
  - Currency: `NumberFormat.getCurrencyInstance(locale)` + `Currency.getInstance(isoCode)`. Fraction digits come from
    `Currency.defaultFractionDigits` (JPY 0, BHD/KWD 3), never a hardcoded 2. Symbol placement is locale-driven.
  - Units and percent: ICU `NumberFormatter` / `MeasureFormat`.
- **Native digits:** locales such as `ar-EG`, `fa`, `ne` may display native digits. Display follows the locale default.
  **Input parsing MUST accept native and ASCII digits.** Storage and machine exports always use ASCII.
- **Input parsing (MUST):**
  - Parse to `BigDecimal` (`DecimalFormat.setParseBigDecimal(true)`), never through `Double`
    (`features/calculations.md`, *Exact decimals*).
  - Use the formatting locale's `DecimalFormatSymbols`: decimal separator, grouping separator, minus sign including U+2212, native digits.
  - Additionally accept `.` and `,` as the decimal separator when unambiguous.
  - Reject ambiguous input with a localized error; never guess silently.
  - Accept both separators regardless of the IME.
  - **How separators are read** (`DecimalInputParser` in `:core:ui`):
    - The locale's own symbols win: its decimal separator is always decimal; its grouping separator groups wherever
      the digit groups fit (`1,234` in `en` is 1234) and is read as decimal where they cannot (`1.5` in `tr`).
    - Spaces (also no-break and narrow no-break) and apostrophes always group; a separator that occurs more than
      once can only group.
    - Two different separators: the last one is decimal and the earlier ones group (`1.234,5` is 1234.5 in every
      locale).
    - Valid grouping: first group 1–3 digits, last group 3, groups in between 2 or 3 (also Indian `1,00,000`).
    - A single `.` or `,` the locale does not use, followed by exactly three digits (`1.234` in `fr`), is
      **ambiguous**.
    - Direction marks around signs and numbers (RTL locales) are ignored; a leading `+` is allowed.
- **Dates & times:**
  - Business dates = `LocalDate`. Events = UTC `Instant`, displayed in the device time zone.
  - Display via `DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(…)` or ICU skeletons. **NEVER**
    hardcode patterns like `dd/MM/yyyy` in UI.
  - Pickers use the locale's first day of week (`WeekFields.of(locale)`).
  - The internal calendar is ISO/Gregorian. Optional display of other calendars (Hijri, Buddhist,
    Japanese) via ICU is a domain decision.
  - Relative times via ICU `RelativeDateTimeFormatter`.
- **Units:** store canonical (SI). Display metric or imperial per locale (`LocaleData.getMeasurementSystem`) or domain setting.
- Domain calculations never receive or return formatted strings (`features/calculations.md`).

## 7. Export localization
- **Export language** (Settings → Export): *Same as app* (default) / any supported language. It applies to column
  headers, TXT labels, choice labels, the summary sheet, the footer and the message subject/body. Resolve it via
  `createConfigurationContext(locale)`.
  - Option **"Include value keys"**: adds a column with stable choice keys next to the translated labels.
- **Export format region**: *Same as app / explicit locale / Machine (ISO)*.
  - **XLSX:**
    - numbers are numeric cells and dates are date cells (the recipient's app localizes them); never pre-format numbers as text
    - currency via number format codes using the record's ISO currency
    - headers in the export language
    - sheet names localized, ≤ 31 characters, with `[]:*?/\` removed
  - **CSV:**
    - Machine (ISO) = `.` decimal, no grouping, ISO dates, `,` delimiter
    - localized = the region's decimal separator and date format; delimiter `;` when the decimal separator is `,`
    - always UTF-8 with BOM; never grouping separators in CSV numbers
  - **TXT:** fully localized formatting. For RTL export languages, start the file with RLM (U+200F) and bidi-isolate
    LTR values.
- **File names and ZIP entry names:** ASCII only, `Locale.ROOT`, no translated words or native digits.

## 8. Legal texts & onboarding
- Legal texts per language, their translation and markers, and acceptance (a language change never forces
  re-acceptance): `main/legal-texts.md`. Legally relevant in-app texts are never left in English in a shipped
  language: the list is in `main/privacy-legal.md`, *In-app notices*.
- Region-related legal hints stay neutral ("laws in your country may require…"). No country-specific periods
  unless the user supplies verified content.

## 9. Google Play listing
- Store listing texts per language in `store/<lang>/` (domain-owned). Claude Code writes the English text and
  translates it into every language in `supportedLanguages` automatically (section 10.1). The same applies to the
  "What's new" release notes (`main/release.md`). Screenshots are generated from localized screenshot tests, not produced
  by hand.

## 10. Translation workflow

### 10.1 Automatic translation by Claude Code (MUST)
Claude Code writes the English source **and** all translations in the same task, as part of generating the code. The
user does not need to ask for translations.
- **Which languages:**
  - common strings (`core/l10n/`, master): every language in the *Common languages* list (section 2)
  - domain strings (`domain/<id>/`, domain branch): every language in that domain app's
    `supportedLanguages` (as listed in `domain/`)
  - store listing texts and release notes (`store/<lang>/`, domain branch): every language in `supportedLanguages`
    (`main/release.md` for release notes)
- **When:** whenever a task adds or changes an English string, plural or store text, update every translation of it
  in the same task. A removed string is removed from every language. When a language is added to a list, translate
  everything that exists into it.
- **How:**
  - Translate the meaning in context (translator comment, screen, domain), not word by word. Use the glossaries
    (`i18n/glossary.md`, `i18n/glossary_domain.md`) and update them in the same task (see *Glossaries* below).
  - Keep every placeholder (`%1$s`, `%2$d`), its order number and its type unchanged. Reorder placeholders only as the
    language's grammar requires.
  - Provide every plural category the language needs (e.g., `many` for French, Spanish and Portuguese, all six for Arabic).
  - Respect the max length in the translator comment. Use the formal or informal register recorded in the glossary,
    consistently.
  - Never translate stable keys, file names, brand names or contact values.
- **No review marking:** translated files carry no "translated" or "not reviewed" comment. The user relies on
  Claude Code's translations, and they ship without a native speaker's review.
- **Legal texts are excluded** (`main/legal-texts.md`); Claude Code tells the user at the end of the task which legal
  translations are missing.
- The completeness checks (lint and CI, section 4.4) must pass for every listed language before the task is done.

### 10.2 Human review and tools
- A native speaker may review and correct any translation at any time. Claude Code keeps reviewed wording unless the English source changes.
- A translation tool (Crowdin, Lokalise, Weblate) is optional; choose it with the user.
- Translators work per folder and per topic file: the common folder (`core/l10n/`) is translated once in master and
  reaches every branch by merge; each domain folder is translated in its own branch. A translation-tool setup maps
  the two folders to separate projects or file groups.
- **Glossaries (generated by Claude Code, MUST):**
  - `i18n/glossary.md` (common terms, master-owned) and `i18n/glossary_domain.md` (domain terms, domain-owned)
  - The user does **not** write them. Claude Code creates each file on the first automated translation (section
    10.1) and updates it in every translation task, in the same task as the strings.
  - Content: one section per language with its **register** (formal or informal address; default formal for this
    business app) and a table of key terms: English term, context/meaning, translation, and notes (e.g., "never
    translate", gender, abbreviation). Add every term that recurs across strings or has a domain-specific meaning,
    so all strings use the same translation.
  - When a glossary translation changes, update every string that uses the term, in every file of that language.
  - The user or a reviewer may edit a glossary; Claude Code then follows the edited version.

## 11. Testing (see also `dev/testing.md`)
- Pseudolocales in debug (`pseudoLocalesEnabled = true`): every screen usable in **`en-XA`** and **`ar-XB`**.
- Formatting and parsing unit tests (round-trip) only in target languages (section 2), at least: `en-IN`, `en-NG`,
  `fr-SN`, `es-MX`, `pt-BR`, `ar-EG` (Arabic-Indic digits), `ar-MA`, `ur-PK`, `hi-IN`, `bn-BD` (Bengali digits),
  `mr-IN`, `tr-TR`, `ja-JP`, `zh-Hans-CN`, `th-TH`, `kk-KZ`, a Latin transcription (`hi-Latn-IN`).
- Export golden files per export language × format region.
- Screenshot tests in LTR, RTL, pseudo-expanded, largest font scale, and of the main screens in Arabic, Hindi and a
  Latin transcription.
- CI: missing translations, plural completeness, placeholder mismatches, hardcoded text, non-ASCII file names, and
  the string-file layout checks of section 4.4.
