#!/usr/bin/env python3
"""Memperbarui Timeline Rilis pada README.md dan CHANGELOG.md saat rilis GitHub Actions."""

from datetime import datetime, timezone, timedelta
import os
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
README_PATH = ROOT / "README.md"
CHANGELOG_PATH = ROOT / "CHANGELOG.md"

START_MARKER = "<!-- TIMELINE:START -->"
END_MARKER = "<!-- TIMELINE:END -->"


def main() -> None:
    version = os.environ.get("RELEASE_VERSION", "1.0.0").strip()
    tag = os.environ.get("RELEASE_TAG", f"v{version}").strip()
    code = os.environ.get("RELEASE_CODE", "1").strip()
    sha = os.environ.get("COMMIT_SHA", "local").strip()
    raw_msg = os.environ.get("COMMIT_MSG", "Pembaruan aplikasi KOKORO").strip()
    repo = os.environ.get("REPO_SLUG", "").strip()

    first_line = raw_msg.splitlines()[0].strip() if raw_msg else "Pembaruan aplikasi"
    safe_summary = first_line.replace("|", "\\|")[:110]

    wib = timezone(timedelta(hours=7))
    now_str = datetime.now(wib).strftime("%d %b %Y, %H:%M WIB")

    if repo:
        release_link = f"[{tag}](https://github.com/{repo}/releases/tag/{tag})"
        apk_link = f"[APK Release](https://github.com/{repo}/releases/download/{tag}/KOKORO-{tag}-release.apk)"
    else:
        release_link = f"`{tag}`"
        apk_link = f"`KOKORO-{tag}-release.apk`"

    row = f"| {release_link} | `{code}` | {now_str} | `{sha}` | {safe_summary} | {apk_link} |"

    if README_PATH.exists():
        content = README_PATH.read_text(encoding="utf-8")
        pattern = re.compile(
            rf"({re.escape(START_MARKER)})(.*?)({re.escape(END_MARKER)})",
            re.DOTALL,
        )
        match = pattern.search(content)
        if match:
            block = match.group(2).strip().splitlines()
            header = [
                "| Versi | Build | Tanggal (WIB) | Commit | Ringkasan Perubahan | Unduhan |",
                "| :--- | :---: | :--- | :---: | :--- | :---: |",
            ]
            existing_rows = [
                line for line in block
                if line.startswith("|")
                and not line.startswith("| Versi ")
                and not line.startswith("| :---")
                and f"`{tag}`" not in line
                and f"releases/tag/{tag})" not in line
            ]
            new_table = "\n".join(header + [row] + existing_rows)
            updated = (
                content[: match.start(1)]
                + f"{START_MARKER}\n{new_table}\n{END_MARKER}"
                + content[match.end(3) :]
            )
            README_PATH.write_text(updated, encoding="utf-8")

    entry_md = (
        f"## {tag} (Build {code}) — {now_str}\n"
        f"- **Commit:** `{sha}`\n"
        f"- **Perubahan:** {first_line}\n"
        f"- **Artefak:** `KOKORO-{tag}-release.apk`\n\n"
    )
    if CHANGELOG_PATH.exists():
        old_cl = CHANGELOG_PATH.read_text(encoding="utf-8")
        if f"## {tag} " not in old_cl:
            parts = old_cl.split("\n\n", 1)
            if len(parts) == 2 and parts[0].startswith("# "):
                CHANGELOG_PATH.write_text(
                    parts[0] + "\n\n" + entry_md + parts[1], encoding="utf-8"
                )
            else:
                CHANGELOG_PATH.write_text(entry_md + old_cl, encoding="utf-8")
    else:
        CHANGELOG_PATH.write_text(
            "# Riwayat Perubahan KOKORO\n\n" + entry_md, encoding="utf-8"
        )


if __name__ == "__main__":
    main()
