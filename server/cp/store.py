"""Admin data store: Firestore when FIREBASE_SERVICE_ACCOUNT is set, otherwise a JSON file in
data/state/ (so the nightly job works even before Firebase is set up).

The daily content itself is NOT stored here — it lives in the repo (data/days/*.json).

Firestore collections (all prefixed cp_ so they sit safely beside GovJob Radar's data):
  cp_errors/{id}     problems for Admin › Errors (deduplicated, auto-resolved on recovery)
  cp_status/{name}   heartbeats: nightly, publish
  cp_review/{itemId} items held back by a check: {item, questions, problems, day, status: pending|approved|rejected}
  cp_overrides/{id}  admin hides/edits of published items or questions: {hidden, edits, day}
  cp_reports/{id}    phones: sync problems and users' "report a mistake" (written by the app)
  cp_config/settings admin switches
"""
from __future__ import annotations

import json
import os
from datetime import timedelta
from pathlib import Path

from .util import iso, now_utc, read_json, sha, write_json

DEFAULT_SETTINGS = {"auto_publish": True, "items_per_day": 16, "min_items": 4}


class BaseStore:
    kind = "base"

    def flag(self, code: str, message: str, *, severity: str = "error", origin: str = "server",
             ref: str | None = None, run_url: str | None = None, hint: str | None = None):
        key = sha(f"{origin}|{code}|{ref or ''}", 20)
        print(f"[{severity.upper()}] {code}{' (' + ref + ')' if ref else ''}: {message[:400]}", flush=True)
        self._write_error(key, {"origin": origin, "code": code, "message": message[:1500], "severity": severity,
                                "ref": ref, "run_url": run_url, "hint": hint, "last_at": iso(now_utc()),
                                "resolved": False})

    def resolve(self, code: str, *, origin: str = "server", ref: str | None = None):
        self._resolve_error(sha(f"{origin}|{code}|{ref or ''}", 20))


class LocalStore(BaseStore):
    kind = "local"

    def __init__(self, path: str | Path):
        self.path = Path(path)
        d = read_json(self.path, {}) or {}
        self.errors = d.get("errors", {})
        self.status = d.get("status", {})
        self.review = d.get("review", {})
        self.overrides = d.get("overrides", {})
        self.settings = {**DEFAULT_SETTINGS, **d.get("settings", {})}

    def _write_error(self, key, data):
        cur = self.errors.get(key)
        open_ = cur and not cur.get("resolved")
        data["count"] = cur.get("count", 0) + 1 if open_ else 1
        data["first_at"] = cur.get("first_at") if open_ else data["last_at"]
        self.errors[key] = data

    def _resolve_error(self, key):
        e = self.errors.get(key)
        if e and not e.get("resolved"):
            e.update(resolved=True, resolved_at=iso(now_utc()), resolved_by="auto")

    def get_settings(self):
        return dict(self.settings)

    def set_status(self, name, data):
        self.status.setdefault(name, {}).update(data)

    def get_status(self, name):
        return dict(self.status.get(name, {}))

    def add_review(self, item_id, doc):
        if item_id not in self.review:
            self.review[item_id] = {**doc, "status": "pending", "created_at": iso(now_utc())}

    def review_docs(self, status=None):
        return {k: v for k, v in self.review.items() if status is None or v.get("status") == status}

    def get_overrides(self):
        return dict(self.overrides)

    def cleanup(self, days=90):
        return 0

    def flush(self):
        # Keep the file small: resolved errors older than 30 days and decided reviews older than 60 go.
        cutoff = iso(now_utc() - timedelta(days=30))
        self.errors = {k: v for k, v in self.errors.items() if not (v.get("resolved") and v.get("last_at", "") < cutoff)}
        cutoff2 = iso(now_utc() - timedelta(days=60))
        self.review = {k: v for k, v in self.review.items() if v.get("created_at", "") >= cutoff2}
        write_json(self.path, {"errors": self.errors, "status": self.status, "review": self.review,
                               "overrides": self.overrides, "settings": self.settings})


class FirestoreStore(BaseStore):
    kind = "firestore"

    def __init__(self, credentials_json: str | None = None):
        import firebase_admin
        from firebase_admin import credentials, firestore
        raw = credentials_json or os.environ.get("FIREBASE_SERVICE_ACCOUNT", "")
        info = json.loads(raw)
        if not firebase_admin._apps:
            firebase_admin.initialize_app(credentials.Certificate(info))
        self.db = firestore.client()

    def c(self, name):
        return self.db.collection(f"cp_{name}")

    def _write_error(self, key, data):
        ref = self.c("errors").document(key)
        cur = ref.get()
        cur = cur.to_dict() if cur.exists else None
        if cur and not cur.get("resolved"):
            data["count"] = cur.get("count", 1) + 1
            data["first_at"] = cur.get("first_at", data["last_at"])
        else:
            data["count"] = 1
            data["first_at"] = data["last_at"]
        ref.set(data)

    def _resolve_error(self, key):
        ref = self.c("errors").document(key)
        cur = ref.get()
        if cur.exists and not (cur.to_dict() or {}).get("resolved"):
            ref.update({"resolved": True, "resolved_at": iso(now_utc()), "resolved_by": "auto"})

    def get_settings(self):
        d = self.c("config").document("settings").get()
        s = dict(DEFAULT_SETTINGS)
        if d.exists:
            s.update(d.to_dict() or {})
        else:
            self.c("config").document("settings").set(s)
        return s

    def set_status(self, name, data):
        self.c("status").document(name).set(data, merge=True)

    def get_status(self, name):
        d = self.c("status").document(name).get()
        return d.to_dict() if d.exists else {}

    def add_review(self, item_id, doc):
        ref = self.c("review").document(item_id)
        if not ref.get().exists:
            # Firestore can't store nested arrays of arrays; options lists are fine (array of strings).
            ref.set({**doc, "status": "pending", "created_at": iso(now_utc())})

    def review_docs(self, status=None):
        q = self.c("review")
        if status:
            q = q.where("status", "==", status)
        return {d.id: d.to_dict() for d in q.stream()}

    def get_overrides(self):
        return {d.id: d.to_dict() for d in self.c("overrides").stream()}

    def cleanup(self, days=90):
        """Delete phone reports, resolved errors and old review docs after `days` (privacy policy)."""
        cutoff = iso(now_utc() - timedelta(days=days))
        n = 0
        for d in self.c("reports").where("created_at", "<", cutoff).limit(400).stream():
            d.reference.delete()
            n += 1
        for d in self.c("errors").where("last_at", "<", cutoff).limit(400).stream():
            if (d.to_dict() or {}).get("resolved"):
                d.reference.delete()
                n += 1
        for d in self.c("review").where("created_at", "<", cutoff).limit(400).stream():
            d.reference.delete()
            n += 1
        return n

    def flush(self):
        pass


def open_store(local_path: str | Path) -> BaseStore:
    if os.environ.get("FIREBASE_SERVICE_ACCOUNT", "").strip():
        return FirestoreStore()
    print("FIREBASE_SERVICE_ACCOUNT not set: admin data kept in", local_path)
    return LocalStore(local_path)
