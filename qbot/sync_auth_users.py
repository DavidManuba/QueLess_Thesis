"""
Connect Firebase Authentication accounts with Firestore users/{uid}.

Every account in  Authentication > Users  should have a document  users/{the same UID}.
  - Email/Password accounts  -> role "customer"  (staff/admin records are left alone)
  - Anonymous accounts       -> role "guest"     (these come from "Order as guest" in the app)

This script:
  1. creates users/{uid} for every Authentication account that doesn't have one,
  2. fills in missing basics (uid, email, authProvider) on existing records, without overwriting anything,
  3. lists users/ documents whose ID is NOT an Authentication UID (e.g. added by hand
     with a random ID). Add --delete-orphans to remove them.

Usage (in D:\\Q-Bot, next to serviceAccountKey.json):
    python sync_auth_users.py --dry-run          # only show what would change
    python sync_auth_users.py                    # create / fix records
    python sync_auth_users.py --delete-orphans   # also delete users/ docs with no matching login

The app also does step 1 by itself whenever someone signs in, so you normally run this only once.
"""
import argparse
import os
import sys
import time

KEY_PATH = os.environ.get(
    "GOOGLE_APPLICATION_CREDENTIALS",
    os.path.join(os.path.dirname(os.path.abspath(__file__)), "serviceAccountKey.json"),
)


def now_ms():
    return int(time.time() * 1000)


def is_anonymous(user):
    """Anonymous accounts have no sign-in provider and no email."""
    return not user.provider_data and not user.email


def new_profile(user):
    guest = is_anonymous(user)
    created = getattr(user.user_metadata, "creation_timestamp", None) or now_ms()
    return {
        "uid": user.uid,
        "email": user.email or "",
        "firstName": "",
        "lastName": "",
        "fullName": "Guest" if guest else (user.display_name or ""),
        "role": "guest" if guest else "customer",
        "isGuest": guest,
        "authProvider": "anonymous" if guest else "password",
        "isPwd": False,
        "pwdIdMasked": "",
        "pwdStatus": "none",
        "createdAt": created,
        "syncedAt": now_ms(),
    }


def sync(db, auth_users, dry_run=False, delete_orphans=False):
    created = fixed = 0
    uids = set()
    for user in auth_users:
        uids.add(user.uid)
        ref = db.collection("users").document(user.uid)
        snap = ref.get()
        kind = "guest (anonymous)" if is_anonymous(user) else (user.email or "email account")
        if not snap.exists:
            print(f"CREATE users/{user.uid}  <- {kind}")
            if not dry_run:
                ref.set(new_profile(user))
            created += 1
            continue
        data = snap.to_dict() or {}
        missing = {}
        if not data.get("uid"):
            missing["uid"] = user.uid
        if not data.get("email") and user.email:
            missing["email"] = user.email
        if not data.get("authProvider"):
            missing["authProvider"] = "anonymous" if is_anonymous(user) else "password"
        if "role" not in data:
            missing["role"] = "guest" if is_anonymous(user) else "customer"
        if "isGuest" not in data:
            missing["isGuest"] = is_anonymous(user)
        if missing:
            print(f"FIX    users/{user.uid}  add {sorted(missing)}")
            if not dry_run:
                ref.set(missing, merge=True)
            fixed += 1

    orphans = [s for s in db.collection("users").stream() if s.id not in uids]
    for s in orphans:
        role = (s.to_dict() or {}).get("role", "?")
        action = "DELETE" if delete_orphans else "ORPHAN"
        print(f"{action} users/{s.id}  (role: {role}): no Authentication account has this UID")
        if delete_orphans and not dry_run:
            s.reference.delete()

    note = "  (dry run: nothing written)" if dry_run else ""
    print(f"\nDone. Created {created}, fixed {fixed}, orphans {len(orphans)}"
          + (" deleted" if delete_orphans and not dry_run else "") + note)
    return created, fixed, len(orphans)


def main():
    ap = argparse.ArgumentParser(description="Connect Authentication accounts with Firestore users/{uid}")
    ap.add_argument("--dry-run", action="store_true", help="only show what would change")
    ap.add_argument("--delete-orphans", action="store_true", help="delete users/ docs with no matching Authentication account")
    args = ap.parse_args()

    if not os.path.exists(KEY_PATH):
        sys.exit(f"Service account key not found at:\n  {KEY_PATH}")
    import firebase_admin
    from firebase_admin import auth, credentials, firestore
    firebase_admin.initialize_app(credentials.Certificate(KEY_PATH))
    sync(firestore.client(), auth.list_users().iterate_all(), dry_run=args.dry_run, delete_orphans=args.delete_orphans)


if __name__ == "__main__":
    main()
