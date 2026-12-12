"""
PWD ID Verification Bot  -  QueueLess integration
-------------------------------------------------
Watches Firestore for newly registered users whose PWD status is "pending",
checks their PWD ID number + name on the DOH PWD verification page (in a normal,
visible Chrome window, typing like a person), then writes the result back to
Firestore. The QueueLess app already listens to that document, so the user's
status changes on their phone automatically and joinAppropriateQueue() puts
verified users in the priority queue.

Result written to pwd_verification/{uid}.status (and users/{uid}.pwdStatus):
    verified  - ID found on the DOH list AND the name matches the registration
                (+ expiresAt from "Valid until MM/DD/YYYY", so the app asks to re-verify after it)
    review    - staff should check the physical card on the dashboard:
                ID found but the name did not match, OR the ID is not on the DOH list
                (DOH says "no records found" does not mean the ID is fake: some LGUs
                haven't uploaded their records yet). Change NOT_FOUND_STATUS to "rejected"
                if your adviser wants the old behaviour.
    rejected  - the ID number format is invalid
    (left as "pending" if the site could not be reached - it retries later)

Privacy: pwd_verification and users only hold MASKED details (J******* D****, 06-****-***-***4051).
The bot compares the first letter and the number of letters of each name, which is all the DOH list
shows anyway. The full PWD ID number (needed for the DOH search) is in pwd_id_private/{uid}, which only
staff/admin and this bot can read. On start, the bot also masks any older records that still hold
full names or full ID numbers (or run:  python pwd_verify_bot.py --secure-existing [--dry-run]).

The app reads pwd_verification/{the customer's Firebase Auth UID}. A record with a random
document ID and no userId is NOT linked to any account: the bot marks it but warns you.
Fix old ones once with:   python pwd_verify_bot.py --link-orphans  (add --dry-run to preview)

Automatic mode (recommended): run_bot_forever.bat keeps the bot running and restarts it if it stops;
install_autostart.bat starts it every time this computer logs in. The bot reports its state in
system_status/pwd_bot, so the app tells PWD users "checking automatically" and the dashboard shows it.

Usage:
    python pwd_verify_bot.py                    # watch mode: starts checking as soon as a user registers
    python pwd_verify_bot.py --once             # check everyone pending right now, then exit
    python pwd_verify_bot.py 12-3456-789-0000   # manual check of one ID (no Firestore), then exit
    python pwd_verify_bot.py --interactive      # manual: type IDs one at a time
    python pwd_verify_bot.py --link-orphans     # link records that have no userId (no browser)
    python pwd_verify_bot.py --secure-existing  # mask full names / ID numbers in older records (no browser)

If Cloudflare shows a "verify you are human" check in the browser window,
complete it yourself; the bot waits for the page to be ready.

Setup (once):
    pip install playwright firebase-admin
    Firebase console > Project settings > Service accounts > Generate new private key
    Save it next to this script as serviceAccountKey.json
    (or set the GOOGLE_APPLICATION_CREDENTIALS environment variable to its path).
    NEVER put that key in the Android app or commit it to Git.
"""
import argparse
import os
import random
import re
import socket
import sys
import threading
import time
from datetime import datetime, timedelta, timezone

import firebase_admin
from firebase_admin import credentials, firestore
from google.cloud.firestore_v1.base_query import FieldFilter
from playwright.sync_api import sync_playwright, TimeoutError as PWTimeout

URL = "https://pwd.doh.gov.ph/tbl_pwd_id_verificationlist.php"
ID_FIELD = "#x_pwd_id_number"
SUBMIT = "#btnsubmit"
GRID = "#gmp_tbl_pwd_id_verification"

KEY_PATH = os.environ.get(
    "GOOGLE_APPLICATION_CREDENTIALS",
    os.path.join(os.path.dirname(os.path.abspath(__file__)), "serviceAccountKey.json"),
)
POLL_SECONDS = 60            # backup poll, in case a live update is missed or a lookup failed
MAX_PER_PASS = 10            # lookups per pass, so the site is never hammered
GAP_BETWEEN_LOOKUPS = (8.0, 20.0)   # seconds to wait between two lookups
MAX_FAILS_IN_ROW = 3         # stop if the site keeps failing (e.g. Cloudflare)
NOT_FOUND_STATUS = "review"  # ID not on the DOH list -> staff check the card ("rejected" = old behaviour)

MANILA = timezone(timedelta(hours=8))
UID_PATTERN = re.compile(r"^[A-Za-z0-9]{28}$")          # Firebase Auth UIDs are 28 characters
VALID_UNTIL = re.compile(r"[Vv]alid until\s*\(?\s*(\d{1,2})/(\d{1,2})/(\d{4})")


# --------------------------------------------------------------------------
# Browser part (unchanged: human-like pauses and typing)
# --------------------------------------------------------------------------
def human_pause(min_sec=0.4, max_sec=1.2):
    """Sleep for a random human-like interval."""
    time.sleep(random.uniform(min_sec, max_sec))


def dismiss_modals(page):
    """Close any visible pop-up modal (such as 'No records found')."""
    for btn in page.locator(".bootbox .btn, .modal-footer .btn").all():
        try:
            if btn.is_visible():
                human_pause(0.2, 0.5)
                btn.click()
                human_pause(0.3, 0.6)
        except Exception:
            pass


def human_type(page, selector, text):
    """Click the field, clear existing text naturally, and type character by character."""
    field = page.locator(selector)
    field.click()
    human_pause(0.2, 0.5)

    # Select all and backspace instead of instant .fill("")
    page.keyboard.press("Control+A")
    human_pause(0.1, 0.25)
    page.keyboard.press("Backspace")
    human_pause(0.3, 0.7)

    for char in text:
        # Typing delay between 90ms and 260ms per character
        field.press_sequentially(char, delay=random.randint(90, 260))
        # Occasional slight hesitation (like a human reading the ID card)
        if random.random() < 0.15:
            time.sleep(random.uniform(0.25, 0.6))


def wait_for_form(page, seconds=120):
    """Wait until the search box is visible (gives you time to pass any Cloudflare check)."""
    try:
        page.wait_for_selector(ID_FIELD, state="visible", timeout=seconds * 1000)
        return True
    except PWTimeout:
        return False


def verify(page, pwd_id):
    """Look one ID up on the DOH site. Returns (found, info); found is None on errors."""
    try:
        # Only navigate if we aren't already on the verification page
        if URL not in page.url:
            page.goto(URL, wait_until="domcontentloaded", timeout=60000)

        if not wait_for_form(page):
            return None, "Search form did not load (Cloudflare check not completed?)"

        dismiss_modals(page)

        # Type slowly like a human
        human_type(page, ID_FIELD, pwd_id)

        # Pause briefly after finishing typing before clicking Search
        human_pause(0.6, 1.4)

        try:
            with page.expect_navigation(wait_until="domcontentloaded", timeout=30000):
                page.click(SUBMIT)
        except PWTimeout:
            # Some list pages update via AJAX or stay on the same URL without a full reload
            pass

        # Wait for the results table to appear
        try:
            page.wait_for_selector(GRID, state="attached", timeout=60000)
        except PWTimeout:
            return None, "Results did not load (Cloudflare check not completed?)"

        human_pause(0.8, 1.5)
        dismiss_modals(page)

        grid = page.locator(GRID)
        if grid.count() == 0:
            return False, ""

        grid_text = grid.inner_text()
        if "No records found" in grid_text:
            return False, ""

        details = []
        for r in grid.locator("tr").all():
            cells = [c.strip() for c in r.locator("td").all_inner_texts() if c.strip()]
            if cells and any(pwd_id in c for c in cells):
                details.append(" | ".join(cells))

        if details:
            return True, "\n".join(details)
        return False, ""

    except Exception as exc:
        if "has been closed" in str(exc) or "Target page, context or browser has been closed" in str(exc):
            raise
        return None, f"Unexpected error during verification: {exc}"


def report(pwd_id, ok, info):
    if ok is None:
        print(f"[{pwd_id}] ERROR: {info}")
    elif ok:
        print(f"[{pwd_id}] Verified")
        if info:
            print("   " + info.replace("\n", "\n   "))
    else:
        print(f"[{pwd_id}] Cannot Verify")


# --------------------------------------------------------------------------
# Name matching: registration details vs. the row the DOH site returned
# --------------------------------------------------------------------------
def words(text):
    """Split a name into words, keeping '*' so masked names (J*******) survive."""
    return re.findall(r"[\w*]+", text or "", flags=re.UNICODE)


def wild_eq(a, b):
    """Equal ignoring case; '*' on either side matches any single letter."""
    a, b = a.lower(), b.lower()
    return len(a) == len(b) and all(x == y or x == "*" or y == "*" for x, y in zip(a, b))


def mask_name(name):
    """'Jedidiah David' -> 'J******* D****' (same style as the DOH list). 'M.' -> 'M'."""
    parts = re.sub(r"[.,]", " ", str(name or "")).split()
    return " ".join(w if len(w) <= 1 else w[0].upper() + "*" * (len(w) - 1) for w in parts)


def mask_pwd_id(pwd_id):
    """'06-0407-000-0004051' -> '06-****-***-***4051' (keeps the first 2 and last 4 characters)."""
    s = str(pwd_id or "").strip()
    pos = [i for i, c in enumerate(s) if c.isalnum()]
    if len(pos) <= 6:
        return s
    keep = set(pos[:2] + pos[-4:])
    return "".join("*" if c.isalnum() and i not in keep else c for i, c in enumerate(s))


def required_name_words(data):
    """First, middle and last name words from the registration.
    Uses the real names when stored, otherwise the masked ones."""
    out = []
    for key in ("firstName", "middleName", "lastName"):
        out += words(data.get(key)) or words(data.get(key + "Masked"))
    return out


def name_word_matches(reg_word, site_word):
    """A one-letter word is an initial (e.g. middle name "M" or "M."): only its first letter must match.
    Every other word must have the same length and letters ('*' = any letter)."""
    if len(reg_word) == 1:
        return site_word[:1] == "*" or site_word[:1].lower() == reg_word.lower()
    return wild_eq(reg_word, site_word)


def row_matches_names(row_text, data):
    required = required_name_words(data)
    if not required:
        return False
    site_words = words(row_text)
    return all(any(name_word_matches(w, t) for t in site_words) for w in required)


def decide(found, info, data):
    """Turn the DOH lookup into (status, note)."""
    if not found:
        return NOT_FOUND_STATUS, ("PWD ID number was not found on the DOH PWD verification list. "
                                  "DOH: this does not always mean the ID is fake. Staff: check the physical card.")

    rows = [r for r in (info or "").split("\n") if r.strip()]
    if not required_name_words(data):
        return "review", "ID found on the DOH list, but no name is stored to compare. DOH row: " + (rows[0][:250] if rows else "")

    for row in rows:
        if row_matches_names(row, data):
            return "verified", "Matched on DOH list: " + row[:250]

    return "review", "ID found on the DOH list, but the name did not match the registration. DOH row: " + (rows[0][:250] if rows else "")


# --------------------------------------------------------------------------
# Firestore part
# --------------------------------------------------------------------------
def init_db():
    if not os.path.exists(KEY_PATH):
        sys.exit(
            f"Service account key not found at:\n  {KEY_PATH}\n"
            "Firebase console > Project settings > Service accounts > Generate new private key,\n"
            "then save it as serviceAccountKey.json next to this script."
        )
    firebase_admin.initialize_app(credentials.Certificate(KEY_PATH))
    return firestore.client()


def now_ms():
    return int(time.time() * 1000)  # the app stores createdAt/updatedAt in milliseconds


def parse_valid_until(text):
    """'ID Valid until (05/19/2031)' -> end of that day, Philippine time, in milliseconds."""
    m = VALID_UNTIL.search(text or "")
    if not m:
        return None
    month, day, year = (int(x) for x in m.groups())
    return int(datetime(year, month, day, 23, 59, 59, tzinfo=MANILA).timestamp() * 1000)


def account_uid(doc_id, data):
    """The app account (Firebase Auth UID) this record belongs to, or None if it isn't linked."""
    return data.get("userId") or (doc_id if UID_PATTERN.match(doc_id) else None)


def masked_name(data):
    return " ".join(x for x in (data.get("firstNameMasked"), data.get("lastNameMasked")) if x) or "Customer"


def heartbeat(db, state, detail=""):
    """Tell the app and dashboard whether the automatic checker is running.
    state: online | checking | needs_attention | offline"""
    if db is None:
        return
    try:
        db.collection("system_status").document("pwd_bot").set({
            "state": state, "detail": detail, "lastSeen": now_ms(), "host": socket.gethostname(),
        }, merge=True)
    except Exception as exc:          # never let status reporting stop the bot
        print("(could not update bot status:", exc, ")")


def write_result(db, doc, data, status, note):
    """
    Saves the result with MERGE (keeps the app's fields: userId, names, email) to:
      - this record,
      - pwd_verification/{uid} if this record has a different ID (that's what the app reads),
      - users/{uid}.pwdStatus,
      - verification_log (for the dashboard's report), for verified / rejected.
    Returns the linked account UID, or None.
    """
    ts = now_ms()
    uid = account_uid(doc.id, data)
    update = {"status": status, "botNotes": note, "updatedAt": ts, "botCheckedAt": ts}
    expires = None
    if status == "verified":
        update.update({"verifiedAt": ts, "verifiedByName": "DOH bot", "declineReason": ""})
        expires = parse_valid_until(note)
        if expires:
            update["expiresAt"] = expires
    elif status == "rejected":
        update.update({"verifiedByName": "DOH bot", "declineReason": note})

    masked_id = data.get("pwdIdMasked") or mask_pwd_id(data.get("pwdIdNumber", ""))
    batch = db.batch()
    batch.set(doc.reference, update, merge=True)
    if uid:
        if uid != doc.id:
            batch.set(db.collection("pwd_verification").document(uid),
                      {**update, "userId": uid, "isPwd": True, "pwdIdMasked": masked_id}, merge=True)
        user_fields = {"pwdStatus": status}
        if expires:
            user_fields["pwdExpiresAt"] = expires
        batch.set(db.collection("users").document(uid), user_fields, merge=True)
    if status in ("verified", "rejected"):
        batch.set(db.collection("verification_log").document(), {
            "userId": uid or doc.id, "customerName": masked_name(data),
            "pwdIdMasked": masked_id,
            "decision": "verified" if status == "verified" else "declined",
            "reason": note[:300], "expiresAt": expires or 0,
            "staffName": "DOH bot", "staffUid": "", "at": ts,
        })
    batch.commit()
    return uid


def full_pwd_id(db, doc_id, data):
    """The full PWD ID number: from the locked pwd_id_private record (older records: their own field)."""
    for key in [k for k in (account_uid(doc_id, data), doc_id) if k]:
        snap = db.collection("pwd_id_private").document(key).get()
        if snap.exists and (snap.to_dict() or {}).get("pwdIdNumber"):
            return str(snap.to_dict()["pwdIdNumber"])
    return str(data.get("pwdIdNumber", "") or "")


def process_doc(page, db, doc):
    """Check one pending registration. Returns False if the site lookup failed."""
    data = doc.to_dict() or {}
    pwd_id = re.sub(r"\s+", "", full_pwd_id(db, doc.id, data))
    if not pwd_id:
        write_result(db, doc, data, "review", "No PWD ID number on file. Staff: check the physical card.")
        print(f"[{doc.id}] review: no PWD ID number on file")
        return True
    if not account_uid(doc.id, data):
        print(f"[{doc.id}] WARNING: not linked to an app account (random ID, no userId). "
              "The app won't see this result. Run --link-orphans or delete this test record.")

    # Obviously bad IDs never need to touch the DOH site
    if not re.fullmatch(r"[0-9][0-9-]{7,29}", pwd_id):
        write_result(db, doc, data, "rejected", "PWD ID number format is invalid.")
        print(f"[{doc.id}] rejected: invalid ID format")
        return True

    found, info = verify(page, pwd_id)
    report(pwd_id, found, info)
    if found is None:
        return False  # leave it pending, try again next pass

    status, note = decide(found, info, data)
    uid = write_result(db, doc, data, status, note)
    print(f"[{doc.id}] -> {status}   (app account: {uid or 'NOT LINKED'})")
    return True


def link_orphans(db, dry_run=False):
    """
    Records with a random ID and no userId: find the account with the same PWD ID (users/{uid}.pwdIdMasked)
    is the same, and copy the record to pwd_verification/{uid} (what the app reads).
    """
    linked = skipped = 0
    for snap in db.collection("pwd_verification").stream():
        data = snap.to_dict() or {}
        if account_uid(snap.id, data):
            continue
        pwd_id = full_pwd_id(db, snap.id, data).strip()
        masked = mask_pwd_id(pwd_id)
        matches = []
        if pwd_id:
            found = {}
            for field, value in (("pwdIdMasked", masked), ("pwdIdNumber", pwd_id)):   # new accounts / older accounts
                for m in db.collection("users").where(filter=FieldFilter(field, "==", value)).stream():
                    found[m.id] = m
            matches = list(found.values())
        matches = [m for m in matches if m.id != snap.id]   # ignore junk users/{randomId} made by older bot runs
        if len(matches) != 1:
            print(f"[{snap.id}] SKIPPED: {len(matches)} app account(s) registered PWD ID '{pwd_id}'.")
            skipped += 1
            continue
        uid = matches[0].id
        print(f"[{snap.id}] -> account {uid}  (status: {data.get('status')})")
        if not dry_run:
            copy = {k: v for k, v in data.items() if k not in UNMASKED_FIELDS}
            copy.update({"userId": uid, "isPwd": True, "pwdIdMasked": masked, "updatedAt": now_ms()})
            batch = db.batch()
            batch.set(snap.reference, {"userId": uid}, merge=True)
            batch.set(db.collection("pwd_verification").document(uid), copy, merge=True)
            user_fields = {"pwdStatus": data.get("status", "pending")}
            if data.get("expiresAt"):
                user_fields["pwdExpiresAt"] = data["expiresAt"]
            batch.set(db.collection("users").document(uid), user_fields, merge=True)
            batch.set(db.collection("pwd_id_private").document(uid), {"pwdIdNumber": pwd_id, "createdAt": now_ms()}, merge=True)
            batch.commit()
        linked += 1
    print(f"Done. Linked {linked}, skipped {skipped}." + ("  (dry run: nothing written)" if dry_run else ""))
    return linked, skipped


UNMASKED_FIELDS = ("firstName", "middleName", "lastName", "pwdIdNumber")


def secure_existing(db, dry_run=False):
    """
    Older records still hold full names / full PWD ID numbers. This keeps only masked copies:
      pwd_verification: names -> *Masked, ID -> pwdIdMasked (full ID moved to pwd_id_private/{uid})
      users:            ID -> pwdIdMasked, middle name removed (the account keeps first + last name)
      user_orders, staff_order_history, verification_log: ID -> pwdIdMasked
    Safe to run any number of times. Returns how many documents were changed.
    """
    DELETE = firestore.DELETE_FIELD
    changes = []          # (ref, update, private_key, full_id)

    for snap in db.collection("pwd_verification").stream():
        data = snap.to_dict() or {}
        old = [k for k in UNMASKED_FIELDS if k in data]
        if not old:
            continue
        update = {k: DELETE for k in old}
        for k in ("firstName", "middleName", "lastName"):
            if data.get(k) and not data.get(k + "Masked"):
                update[k + "Masked"] = mask_name(data[k])
        full = str(data.get("pwdIdNumber") or "").strip()
        if full:
            update["pwdIdMasked"] = mask_pwd_id(full)
        changes.append((snap.reference, update, account_uid(snap.id, data) or snap.id, full))

    for snap in db.collection("users").stream():
        data = snap.to_dict() or {}
        if "pwdIdNumber" not in data and "middleName" not in data:
            continue
        update = {}
        if "pwdIdNumber" in data:
            update["pwdIdNumber"] = DELETE
            update["pwdIdMasked"] = mask_pwd_id(data.get("pwdIdNumber"))
        if "middleName" in data:
            update["middleName"] = DELETE
            if data.get("middleName"):
                update["fullName"] = " ".join(x for x in (data.get("firstName"), data.get("lastName")) if x)
        changes.append((snap.reference, update, None, ""))

    for coll in ("user_orders", "staff_order_history", "verification_log"):
        for snap in db.collection(coll).where(filter=FieldFilter("pwdIdNumber", ">=", "")).stream():
            data = snap.to_dict() or {}
            changes.append((snap.reference,
                            {"pwdIdNumber": DELETE, "pwdIdMasked": mask_pwd_id(data.get("pwdIdNumber"))}, None, ""))

    for ref, update, key, full in changes:
        print(f"  mask {ref.path if hasattr(ref, 'path') else ref.id}: {', '.join(sorted(update))}")
    if dry_run or not changes:
        print(f"Secure existing records: {len(changes)} to change." + ("  (dry run: nothing written)" if dry_run else ""))
        return len(changes)

    batch, n = db.batch(), 0
    for ref, update, key, full in changes:
        if full and key:   # save the full ID in the locked record first
            batch.set(db.collection("pwd_id_private").document(key), {"pwdIdNumber": full, "createdAt": now_ms()}, merge=True)
            n += 1
        batch.update(ref, update)
        n += 1
        if n >= 400:
            batch.commit()
            batch, n = db.batch(), 0
    if n:
        batch.commit()
    print(f"Secure existing records: masked {len(changes)} document(s).")
    return len(changes)


wake = threading.Event()


def watch_pending(db):
    """Live listener: wakes the main loop the moment a new pending registration appears."""
    def on_change(docs, changes, read_time):
        if any(c.type.name in ("ADDED", "MODIFIED") for c in changes):
            wake.set()

    return (
        db.collection("pwd_verification")
        .where(filter=FieldFilter("status", "==", "pending"))
        .on_snapshot(on_change)
    )


def run_pass(page, db, state):
    docs = list(
        db.collection("pwd_verification")
        .where(filter=FieldFilter("status", "==", "pending"))
        .limit(MAX_PER_PASS)
        .stream()
    )
    if not docs:
        print(time.strftime("[%H:%M:%S]"), "No pending PWD registrations.")
        heartbeat(db, "online", "Watching for new PWD registrations")
        return

    print(time.strftime("[%H:%M:%S]"), f"{len(docs)} pending registration(s) to check.")
    heartbeat(db, "checking", f"Checking {len(docs)} PWD ID(s) on the DOH list")
    for i, doc in enumerate(docs):
        if process_doc(page, db, doc):
            state["fails"] = 0
        else:
            state["fails"] += 1
            if state["fails"] >= MAX_FAILS_IN_ROW:
                heartbeat(db, "needs_attention", "The DOH site keeps failing (Cloudflare check?). Someone must open the bot's Chrome window.")
                raise RuntimeError(
                    "The DOH site failed several times in a row (Cloudflare check?). "
                    "Stopping so it isn't hammered. Complete the check in Chrome and restart."
                )
        if i < len(docs) - 1:
            human_pause(*GAP_BETWEEN_LOOKUPS)
    heartbeat(db, "online", "Watching for new PWD registrations")


# --------------------------------------------------------------------------
# Entry point
# --------------------------------------------------------------------------
def main():
    parser = argparse.ArgumentParser(description="QueueLess PWD ID verification bot")
    parser.add_argument("ids", nargs="*", help="manual check of these PWD IDs (no Firestore)")
    parser.add_argument("--once", action="store_true", help="check pending users once, then exit")
    parser.add_argument("--interactive", action="store_true", help="type IDs one at a time")
    parser.add_argument("--link-orphans", action="store_true", help="link records that have no userId, then exit (no browser)")
    parser.add_argument("--secure-existing", action="store_true", help="mask full names / ID numbers in older records, then exit")
    parser.add_argument("--dry-run", action="store_true", help="with --link-orphans or --secure-existing: only show what would change")
    args = parser.parse_args()

    db = None if (args.ids or args.interactive) else init_db()
    if args.link_orphans:
        link_orphans(db, dry_run=args.dry_run)
        return
    if args.secure_existing:
        secure_existing(db, dry_run=args.dry_run)
        return
    if db is not None:
        try:
            secure_existing(db)      # older records -> masked (does nothing once they're done)
        except Exception as exc:
            print("(could not mask older records:", exc, ")")

    with sync_playwright() as p:
        browser = p.chromium.launch(
            channel="chrome",
            headless=False,
            args=["--disable-blink-features=AutomationControlled"],
        )
        context = browser.new_context(viewport={"width": 1280, "height": 800})
        page = context.new_page()

        try:
            page.goto(URL, wait_until="domcontentloaded", timeout=60000)
            print("Opening site... complete any Cloudflare check in the browser window.")
            heartbeat(db, "needs_attention", "Starting: complete the Cloudflare check in the bot's Chrome window if one appears")
            if wait_for_form(page):
                print("Site ready.")
                heartbeat(db, "online", "Watching for new PWD registrations")

            if args.ids:
                for idx, pwd_id in enumerate(args.ids):
                    report(pwd_id, *verify(page, pwd_id.strip()))
                    if idx < len(args.ids) - 1:
                        human_pause(*GAP_BETWEEN_LOOKUPS)
            elif args.interactive:
                print("PWD ID Verification Bot  (press Enter on an empty line to quit)")
                while True:
                    pwd_id = input("\nEnter PWD ID number: ").strip()
                    if not pwd_id:
                        break
                    report(pwd_id, *verify(page, pwd_id))
            else:
                state = {"fails": 0}
                if args.once:
                    run_pass(page, db, state)
                else:
                    print("Watching Firestore for new PWD registrations. Press Ctrl+C to stop.")
                    listener = watch_pending(db)
                    try:
                        while True:
                            wake.clear()
                            run_pass(page, db, state)
                            # Sleeps until a new registration arrives (or the backup poll time)
                            wake.wait(timeout=POLL_SECONDS + random.uniform(0, 15))
                    finally:
                        listener.unsubscribe()
        except KeyboardInterrupt:
            print("\nStopped.")
        finally:
            heartbeat(db, "offline", "Bot stopped")
            try:
                browser.close()
            except Exception:
                pass

    print("\nDone.")


if __name__ == "__main__":
    try:
        main()
    except Exception as e:
        if "has been closed" in str(e) or "Target page, context or browser has been closed" in str(e):
            print("\nThe browser window was closed. Keep the Chrome window open while the bot runs.")
        else:
            print(f"\nFatal error: {e}")
            sys.exit(1)
