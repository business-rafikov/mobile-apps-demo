# Developer Contacts page

A screen that lets the user contact the developer (publisher) of the app by **WhatsApp** (optional), **Telegram** or
**email**.
Common functionality (master-owned). Contact values come from the domain properties, so a domain app can
have its own contacts without code changes.

## Entry point & placement
- Settings → About → **Developer contacts** (`features/settings.md`). Implemented in `:feature:settings`.
- Intent building lives in `:core:share` (`ContactIntents.kt`), next to the export share targets (`features/sharing.md`).

## Configuration (domain properties, `main/branches.md`)
| Key | Meaning | Validation (build-logic, MUST) |
|---|---|---|
| `developerWhatsapp` | **Optional.** WhatsApp username without `@` (the part after `wa.me/`). Empty = no WhatsApp contact | Empty, or 3–35 chars of `[a-z0-9._]`, at least one letter, not starting or ending with `.`, not starting with `www.` |
| `developerTelegram` | Telegram username without `@` (the part after `t.me/`) | `[A-Za-z][A-Za-z0-9_]{3,30}[A-Za-z0-9]` (5–32 chars) |
| `supportEmail` | Existing key, reused for the email contact | Existing rules |

- **`developerWhatsapp` is optional.** The key is always defined, but its value may be empty (`developerWhatsapp=`,
  in the defaults or as an override in `domain.properties`). Build-logic lists it in `OPTIONAL_KEYS`, which skips
  the non-empty check. The format check applies only when a value is set. `developerTelegram` and `supportEmail` stay
  required.
- Both keys are defined in `domain.defaults.properties.example` (and the local `domain.defaults.properties`) and are build-logic mandatory keys. They are **not** in
  `requiredForRelease`; they are publisher details like the support and legal keys (`main/branches.md`, *Key
  reference*).
- Until the publisher's real values are filled in, the defaults are the placeholder `TODO`. Validation accepts it,
  but release builds fail while either value is still `TODO` (`main/branches.md`). The UI needs no special handling for
  it, because it can only appear in debug builds.
- They become `DomainProperties.DEVELOPER_WHATSAPP` (`""` when not provided) and `DomainProperties.DEVELOPER_TELEGRAM`. Never hardcode the values
  or the resulting links anywhere else.
- Store only the identifier, never a full URL. The app builds the link itself, so a configuration value can never
  point to an arbitrary host.
- `domain.properties.example` lists both keys as commented-out optional overrides, under *Support & legal*.
  An empty `developerWhatsapp=` override hides the contact.
- Validation tests: `build-logic/settings-plugin/src/test` (`DomainPropertiesTest`).

## Links & intents
| Contact | Link | Intent |
|---|---|---|
| WhatsApp | `https://wa.me/<developerWhatsapp>` | `ACTION_VIEW` |
| Telegram | `https://t.me/<developerTelegram>` | `ACTION_VIEW` |
| Email | `mailto:<supportEmail>` | `ACTION_SENDTO` with `EXTRA_SUBJECT` |

- Build URIs with `Uri.Builder` (`scheme("https")`, fixed `authority`, `appendPath(value)`), never by string
  concatenation or string formatting.
- The `https` links are handled by the installed messenger via its app links, or by the browser otherwise. Do not
  call `setPackage`: this keeps it working with WhatsApp Business and third-party Telegram clients.
- `wa.me/<username>` is WhatsApp's documented username link format, but WhatsApp is rolling out usernames region by
  region (2026). Where it isn't available yet, the link may open WhatsApp or the browser without starting a chat.
  Check it during manual QA.
- **No permission** is needed: the app only fires an intent (`main/permissions.md`).
- Email subject: a localized string resource that includes the app name (for example "Question about %1$s"). No
  body, no attachments and no device, record or diagnostics data. Diagnostics are sent only via *Send diagnostics*
  (`main/robustness.md`).
- The `mailto:` `<queries>` entry already exists (`features/sharing.md`). The `https` view intents need no `<queries>`, because
  the app does not query for them: call `startActivity` directly.
- Catch `ActivityNotFoundException` and show a localized snackbar with a **Copy** action that copies the displayed
  contact value. This copies developer contact data only, never user data.

## UI
- One list item per contact: an icon, a localized label ("WhatsApp", "Telegram", "Email") and the value
  (`@<username>` for WhatsApp and Telegram, the email address). Tapping the item opens the link.
- **WhatsApp is shown only when `DEVELOPER_WHATSAPP` is not empty.** When it is empty, the WhatsApp item is not
  rendered at all: no disabled item, no placeholder, no gap, and no WhatsApp URI is built. The list then shows
  Telegram and email only.
- The icons are generic ones in the user's icon style (`main/ui.md`): a speech bubble for both messengers and an
  envelope for email, never the WhatsApp or Telegram logos
  (`main/architecture.md`, *Third-party names and logos*).
- The screen shows no loading, empty or error states: the values are compile-time constants.
- A short localized hint under the list: messages are sent through the chosen third-party app, whose privacy policy
  applies, and the user should not send personal data about third parties.

## Localization (`main/localization.md`)
- Labels, the subject and the hint are string resources with translator comments. Contact values are never
  translated.
- Usernames and email addresses are always LTR. In RTL layouts, wrap them with
  `BidiFormatter.unicodeWrap(value, TextDirectionHeuristics.LTR)`.

## Privacy & legal
- No data leaves the app automatically. The user chooses to contact the developer and writes the message in a third-party app.
- The privacy policy covers these messages in its section *If you contact us*: what the developer receives, and that
  the provider's own policy applies to the channel. Its wording is `TODO(legal-review)`.

## Tests (`dev/testing.md`)
- Unit tests (`:core:share`): the URIs built for WhatsApp, Telegram and email, and the email intent's action, subject
  and absence of extras beyond the subject. The contact list omits WhatsApp when its value is empty.
- Build-logic tests (`DomainPropertiesTest`): an empty `developerWhatsapp` is accepted; an empty `developerTelegram`
  still fails.
- Screenshot tests: light/dark, LTR/RTL (value direction), `en-XA`, largest font scale, and without WhatsApp.
- The action and URI of the intent for each contact are checked with Robolectric, so no device is needed.
- Manual QA before release: tap each contact on a device with WhatsApp, WhatsApp Business, Telegram, and none of them.
  If the domain app has no WhatsApp username, check that the item is absent.
