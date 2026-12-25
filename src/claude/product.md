# Product summary

What the app is, for whom, and what is out of scope. This file is the only place for the product summary
(CLAUDE.md §1, *Product summary*).

A native **Android-only** app for **adult business users** (18+) that:

1. **Captures** business records via photo (camera or picker), audio (microphone or picker), QR and barcodes read from
   photos, and manual form input.
2. **Calculates** basic derived values from entered data.
3. **Organises** the work around the records, the same in every domain app: **contacts** (typed in or copied one at a
   time from the phone's contacts, sorted into groups such as sellers, buyers or debtors), a simple **task tracker** (assignee, related contacts, deadline, cost, photos and
   audio), a two-level **category** tree for records, and links between records, tasks and contacts.
4. **Stores** everything **locally on the device only**, with **optional encryption** (off by default, Settings →
   Security) and an optional **App lock**.
5. **Exports** records as **spreadsheet (XLSX, CSV)** or **text (TXT)** files and **sends** them via
   **Email, WhatsApp or Telegram**, with the target app opened and the file attached. Export encryption
   (password-protected archive) is optional and off by default, with the password optionally remembered. Storage and export
   encryption are both configured only on Settings → Security.
6. **Backs up and restores** all data as a file the user keeps (optionally password-protected), and **deletes all
   data** on request.
7. **Auto-deletes** records after a **user-configurable retention period**.
8. Is **localized** for many languages and regions.
9. Keeps a **local diagnostics log** that leaves the device only when the user sends it, shows the developer's
   contacts, and asks for a Google Play rating through Google's in-app review card (Google decides when it appears).

The concrete domain is defined per domain branch in `claude/domain/` (*Domain lookup*, CLAUDE.md §1).
`master` contains only common functionality and the master domain (`:domain:master`), which exercises it.

Out of scope unless the user says otherwise: iOS, web, cloud sync, user accounts, servers,
analytics, ads, accessibility work beyond platform defaults.
