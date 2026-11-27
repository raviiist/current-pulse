#!/usr/bin/env python3
"""Called when a workflow itself failed (install error, crash, timeout): writes WORKFLOW_FAILED to
Admin › Errors. If even this cannot run, Admin › Health still turns red because the heartbeat goes stale."""
import sys
from pathlib import Path

HERE = Path(__file__).parent
sys.path.insert(0, str(HERE))


def main():
    name = sys.argv[1] if len(sys.argv) > 1 else "workflow"
    try:
        from cp.store import open_store
        from cp.util import iso, now_utc
        from run_nightly import run_url
        store = open_store(HERE.parent / "data" / "state" / "admin.json")
        store.flag("WORKFLOW_FAILED", f"The '{name}' GitHub job failed. Open the run to see the log.",
                   severity="critical", origin="workflow", ref=name, run_url=run_url(),
                   hint="Usually an expired secret or a package problem. The log's last red step shows why.")
        if name == "nightly":
            store.set_status("nightly", {"state": "failed", "last_failed": iso(now_utc()), "run_url": run_url()})
        store.flush()
    except Exception as e:  # noqa: BLE001
        print(f"could not report failure: {e}")


if __name__ == "__main__":
    main()
