"""Dedicated Chrome Native Messaging stdio entrypoint (nova_native_host.exe).

Design & Protocol Guarantees:
- stdout is RESERVED EXCLUSIVELY for 4-byte little-endian (<I) length-prefixed UTF-8 JSON frames.
- Never prints banners, warnings, or tracebacks to stdout.
- Sets Windows stdin/stdout to binary mode (O_BINARY) to prevent CR/LF frame corruption.
- Logs fatal startup/host errors strictly to %LOCALAPPDATA%\\NOVA\\logs\\native_host.log (or stderr).
"""

from __future__ import annotations

import argparse
from pathlib import Path
import sys
import traceback
from typing import BinaryIO, List, Optional

from config_schema import (
    default_config_path,
    default_data_dir,
    default_db_path,
    load_config,
)
from native_host import run_native_host_stdio
from queue_store import QueueStore


def _enable_windows_binary_stdio() -> None:
    if sys.platform != "win32":
        return
    try:
        import msvcrt  # type: ignore
        import os

        for stream in (sys.stdin, sys.stdout):
            try:
                msvcrt.setmode(stream.fileno(), os.O_BINARY)
            except Exception:
                pass
    except Exception:
        pass


def _log_host_error(data_dir: Path, message: str) -> None:
    try:
        log_dir = data_dir / "logs"
        log_dir.mkdir(parents=True, exist_ok=True)
        with (log_dir / "native_host.log").open("a", encoding="utf-8") as fh:
            fh.write(message.rstrip() + "\n")
    except Exception:
        pass
    if sys.stderr is not None:
        try:
            sys.stderr.write(message.rstrip() + "\n")
            sys.stderr.flush()
        except Exception:
            pass


def main(
    argv: Optional[List[str]] = None,
    *,
    stdin: Optional[BinaryIO] = None,
    stdout: Optional[BinaryIO] = None,
) -> int:
    parser = argparse.ArgumentParser(description="NOVA Chrome Native Messaging Host (com.nova.local_bridge)")
    parser.add_argument("--config", type=Path, default=default_config_path(), help="Path to config.json")
    parser.add_argument("--data-dir", type=Path, default=None, help="Override local data directory")
    parser.add_argument(
        "--native-host",
        action="store_true",
        help="Optional compatibility flag (this entrypoint always runs as Native Messaging stdio host)",
    )
    # Chrome appends chrome-extension://<id>/ as an extra positional argument.
    args, _unknown = parser.parse_known_args(argv)

    if stdin is None and stdout is None:
        _enable_windows_binary_stdio()

    cfg = load_config(args.config)
    data_dir = args.data_dir or Path(cfg.get("data_dir") or default_data_dir())
    store: Optional[QueueStore] = None
    try:
        store = QueueStore(default_db_path(data_dir))
        run_native_host_stdio(store, cfg, stdin=stdin, stdout=stdout)
        return 0
    except Exception as err:
        _log_host_error(data_dir, f"[nova_native_host] fatal error: {err}\n{traceback.format_exc()}")
        return 1
    finally:
        if store is not None:
            store.close()


if __name__ == "__main__":
    raise SystemExit(main())
