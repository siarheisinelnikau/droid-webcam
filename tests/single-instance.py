#!/usr/bin/env python3
"""Verify ownership and recovery using separate desktop host processes."""
from contextlib import contextmanager
import os
from pathlib import Path
from queue import Queue
import subprocess
import sys
import tempfile
from threading import Thread


@contextmanager
def launch(host, environment):
    with subprocess.Popen(
        [host, "serve", "127.0.0.1:0"], stdin=subprocess.PIPE, stdout=subprocess.PIPE,
        stderr=subprocess.PIPE, text=True, env=environment,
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


def check_lifecycle(host, environment):
    with launch(host, environment) as (first, lines):
        assert_primary(first, lines)
        with launch(host, environment) as (second, duplicate):
            assert_secondary(second, duplicate)
        stop(first)

    with launch(host, environment) as (first, first_lines):
        with launch(host, environment) as (second, second_lines):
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
    with launch(host, environment) as (fresh, lines):
        assert_primary(fresh, lines)
        stop(fresh)


def main():
    host = Path(sys.argv[1]).resolve()
    with tempfile.TemporaryDirectory() as isolated:
        environment = dict(os.environ, DROID_WEBCAM_CONFIG_DIR=isolated)
        settings = [host, "updates"]
        def updates(*arguments):
            return subprocess.check_output([*settings, *arguments], env=environment, text=True, timeout=10)

        assert "Check for updates on startup: on" in updates()
        updates("startup", "off")
        assert "Check for updates on startup: off" in updates()
        check_lifecycle(host, environment)
        updates("startup", "on")
        assert "Check for updates on startup: on" in updates()
    print("Single-instance, recovery, and startup settings checks passed")


if __name__ == "__main__":
    main()
