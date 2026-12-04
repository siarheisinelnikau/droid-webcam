#!/usr/bin/env python3
"""Run the startup splash timing checks on the JVM (no Android SDK needed)."""
import os
from pathlib import Path
import subprocess
import tempfile


def main():
    android = Path(__file__).resolve().parents[1]
    java_bin = Path(os.environ["JAVA_HOME"]) / "bin" if "JAVA_HOME" in os.environ else None

    def java(command):
        return str(java_bin / command) if java_bin is not None else command

    with tempfile.TemporaryDirectory() as classes:
        subprocess.run(
            [java("javac"), "--release", "8", "-Xlint:-options", "-d", classes,
             android / "src/com/droidwebcam/SplashTimeline.java", android / "tests/SplashTimelineTest.java"],
            check=True,
        )
        subprocess.run([java("java"), "-cp", classes, "com.droidwebcam.SplashTimelineTest"], check=True)


if __name__ == "__main__":
    main()
