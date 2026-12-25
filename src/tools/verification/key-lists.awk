# Used only by tools/update-dependency-verification.sh.
# First file: the reviewed verification-metadata.xml. Second file: the one Gradle regenerated.
# Prints the regenerated components under the reviewed <configuration>, plus the keys in `approved`
# ("<fingerprint>=<group> ..."). Keys that Gradle trusted on its own are left out and written to `unapproved`, unless
# they are on the reviewed ignore list.

function attribute(line, name,    start, rest) {
    start = index(line, " " name "=\"")
    if (!start) return ""
    rest = substr(line, start + length(name) + 3)
    return substr(rest, 1, index(rest, "\"") - 1)
}

# One trusted scope as text; "" for a line without one.
function scope(line) {
    if (line ~ /<trusted-key /) key = attribute(line, "id")
    if (line !~ /<trusted-key |<trusting /) return ""
    if (attribute(line, "group") attribute(line, "name") attribute(line, "file") == "" && line !~ /\/>/) return ""
    return key " " attribute(line, "group") ":" attribute(line, "name") ":" attribute(line, "version") \
        ":" attribute(line, "file") (attribute(line, "regex") == "true" ? " (regex)" : "")
}

# Ignored keys may be listed by their 16-digit id.
function is_ignored(id) { return (id in ignored) || (substr(id, 25) in ignored) }

function print_approved(before_id,    i) {
    for (i = 1; i <= approvals; i++) {
        if (!written[i] && (before_id == "" || approved_id[i] < before_id)) {
            printf "         <trusted-key id=\"%s\" group=\"%s\"/>\n", approved_id[i], approved_group[i]
            written[i] = 1
        }
    }
}

BEGIN {
    approvals = split(approved, parts, " ")
    for (i = 1; i <= approvals; i++) {
        approved_id[i] = substr(parts[i], 1, 40)
        approved_group[i] = substr(parts[i], 42)
        is_approved[approved_id[i]] = 1
    }
}

/<component / { component = attribute($0, "group") ":" attribute($0, "name") ":" attribute($0, "version") }
/<artifact / { artifact = attribute($0, "name") }

FNR == NR {
    if (!configured) reviewed[++lines] = $0
    if (/<\/configuration>/) configured = 1
    if (/<ignored-key / && !configured) ignored[attribute($0, "id")] = 1
    if ((text = scope($0)) != "") known[text] = 1
    if (/<pgp /) {
        known_file[component "|" artifact "|" attribute($0, "value")] = 1
        known[attribute($0, "value") " " component ":"] = 1 # Gradle repeats a key trusted for one file as a scope
    }
    next
}

FNR == 1 {
    for (i = 1; i <= lines; i++) {
        if (reviewed[i] ~ /<trusted-key /) print_approved(attribute(reviewed[i], "id"))
        if (reviewed[i] ~ /<\/trusted-keys>/) print_approved("")
        print reviewed[i]
    }
}

!generated_configuration_ended {
    if ((text = scope($0)) != "" && !(text in known) && !is_ignored(key) && !(key in is_approved)) print text > unapproved
    if (/<\/configuration>/) generated_configuration_ended = 1
    next
}

/<pgp / {
    id = attribute($0, "value")
    if (!((component "|" artifact "|" id) in known_file)) {
        if (!is_ignored(id) && !(id in is_approved)) print id " " component " (file " artifact ")" > unapproved
        next
    }
}

{ print }
