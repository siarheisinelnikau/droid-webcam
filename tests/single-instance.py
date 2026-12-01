#!/usr/bin/env python3
"""Verify ownership and recovery using separate desktop host processes."""
from contextlib import contextmanager
from pathlib import Path
from queue import Queue
import subprocess
import sys
from threading import Thread


@contextmanager
def launch(host):
    with subprocess.Popen(
        [host, "serve", "127.0.0.1:0"], stdin=subprocess.PIPE, stdout=subprocess.PIPE,
        stderr=subprocess.PIPE, text=True,
    ) as process:
        first_line = Queue()
        Thread(target=lambda: first_line.put(process.stdout.readline()), daemon=True).start()
        try:
            yield process, first_line
        finally:
            if process.poll() is None:
                process.kill()
                process.wait(timeout=10)


def assert_primary(process, lines):
    line = lines.get(timeout=10)
    if not line:
        raise AssertionError(process.stderr.read())
    assert line.startswith("Paste this one-time invitation"), line


def assert_secondary(process, lines):
    assert lines.get(timeout=10) == ""
    assert process.wait(timeout=10) == 0
    assert "Droid Webcam is already running" in process.stderr.read()


def stop(process):
    process.stdin.write("\n")
    process.stdin.flush()
    assert process.wait(timeout=10) == 0


def main():
    host = Path(sys.argv[1]).resolve()
    with launch(host) as (first, lines):
        assert_primary(first, lines)
        with launch(host) as (second, duplicate):
            assert_secondary(second, duplicate)
        stop(first)

    with launch(host) as (first, first_lines):
        with launch(host) as (second, second_lines):
            initial = first_lines.get(timeout=10)
            if initial:
                assert initial.startswith("Paste this one-time invitation")
                assert_secondary(second, second_lines)
                first.kill()
                first.wait(timeout=10)
            else:
                assert first.wait(timeout=10) == 0
                assert "Droid Webcam is already running" in first.stderr.read()
                assert_primary(second, second_lines)
                second.kill()
                second.wait(timeout=10)
    with launch(host) as (fresh, lines):
        assert_primary(fresh, lines)
        stop(fresh)
    print("Single-instance and recovery checks passed")


if __name__ == "__main__":
    main()
