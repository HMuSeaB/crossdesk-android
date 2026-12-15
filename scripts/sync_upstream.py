#!/usr/bin/env python3
"""Sync upstream CrossDesk changes into crossdesk-android with 3-way merge."""

from __future__ import annotations

import argparse
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
BASE_FILE = ROOT / "upstream-base.json"
TEXT_EXTS = {".lua", ".py", ".gradle", ".cpp", ".h", ".hpp", ".c", ".xml", ".properties", ".md", ".txt", ".json"}
REWRITE_EXTS = {".lua", ".py", ".gradle", ".cpp", ".h", ".hpp"}


def run(cmd: list[str], cwd: Path, check: bool = True) -> subprocess.CompletedProcess[bytes]:
    return subprocess.run(cmd, cwd=cwd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, check=check)


def map_upstream_path(rel_path: str) -> str | None:
    if rel_path == "PRIVACY.md":
        return "PRIVACY.md"
    if rel_path == "scripts/generate_mobile_cursors.py":
        return "scripts/generate_mobile_cursors.py"
    if rel_path == "apps/ios/CrossDeskMobile/Resources/ThirdPartyLicenses.json":
        return "android/licenses/ThirdPartyLicenses.json"
    if rel_path.startswith("apps/android/"):
        mapped = "android/" + rel_path[len("apps/android/"):]
        if mapped == "android/app/debug.keystore" or mapped.startswith("android/app/src/pro/"):
            return None
        return mapped
    if rel_path.startswith("libs/wire/"):
        return "core/wire/" + rel_path[len("libs/wire/"):]
    if rel_path.startswith("libs/controller/"):
        return "core/controller/" + rel_path[len("libs/controller/"):]
    if rel_path.startswith("apps/desktop/src/network/lan/"):
        return "core/lan/" + rel_path[len("apps/desktop/src/network/lan/"):]
    if rel_path in (
        "apps/desktop/src/common/private_file.h",
        "apps/desktop/src/common/private_file.cpp",
        "apps/desktop/src/common/windows_unlock_credentials.h",
        "apps/desktop/src/common/credential_store.h",
    ):
        return "core/common/" + Path(rel_path).name
    if rel_path in (
        "apps/desktop/src/gui/runtime/cursor_image_decode.cpp",
        "apps/desktop/src/gui/runtime/unlock_exchange.h",
        "apps/desktop/src/gui/runtime/unlock_exchange.cpp",
        "apps/desktop/src/thumbnail/stb_image.h",
    ):
        return rel_path
    return None


def rewrite_content(local_rel: str, raw: bytes) -> bytes:
    ext = Path(local_rel).suffix.lower()
    if ext not in REWRITE_EXTS:
        return raw
    try:
        text = raw.decode("utf-8")
    except UnicodeDecodeError:
        return raw
    replacements = (
        ("../../../deps/submodules/minirtc", "../../deps/minirtc"),
        ("../../../deps/minirtc", "../../deps/minirtc"),
        ("deps/submodules/minirtc", "deps/minirtc"),
        ("../../../libs/", "../../core/"),
        ("apps/desktop/src/network/lan", "core/lan"),
        ("apps/desktop/src/common", "core/common"),
        ("libs/controller", "core/controller"),
        ("libs/wire", "core/wire"),
        ("apps/android/", "android/"),
        ("ROOT = ANDROID.parents[1]", "ROOT = ANDROID.parent"),
        ("ROOT / 'apps/ios/CrossDeskMobile/Resources/ThirdPartyLicenses.json'", "ANDROID / 'licenses/ThirdPartyLicenses.json'"),
        ("'name': 'cn.crossdesk.mobile'", "'name': 'cn.crossdesk.mobile.pro'"),
        ("parents[3] / 'PRIVACY.md'", "parents[2] / 'PRIVACY.md'"),
        ("rootProject.file('../../scripts/generate_mobile_cursors.py')", "rootProject.file('../scripts/generate_mobile_cursors.py')"),
        ('add_mobile_direct_connection("../../..")', 'add_mobile_direct_connection("../..")'),
        ("    sourceSets.main.jniLibs.srcDirs", "    sourceSets.main.java.srcDirs = ['src/main/java', 'src/pro/java']\n    sourceSets.main.jniLibs.srcDirs"),
        ('"../../../apps/desktop/', '"../../apps/desktop/'),
        ('add_shflags("-Wl,-z,max-page-size=16384", "-Wl,-z,common-page-size=16384", {force = true})', 'add_shflags("-Wl,-z,max-page-size=16384", "-Wl,-z,common-page-size=16384", "-Wl,--no-undefined", {force = true})'),
    )
    for old, new in replacements:
        text = text.replace(old, new)
    if local_rel == "android/app/src/main/java/cn/crossdesk/mobile/LicenseCatalog.java":
        pass
    return text.encode("utf-8")


def git_show_blob(repo_dir: Path, ref: str, rel_path: str) -> bytes | None:
    proc = run(["git", "show", f"{ref}:{rel_path}"], cwd=repo_dir, check=False)
    if proc.returncode != 0:
        return None
    return proc.stdout


def git_resolve_commit(repo_dir: Path, ref: str) -> str:
    return run(["git", "rev-parse", f"{ref}^{{commit}}"], cwd=repo_dir).stdout.decode("utf-8").strip()


def git_submodule_sha(repo_dir: Path, ref: str) -> str:
    for candidate in ("deps/submodules/minirtc", "deps/minirtc"):
        proc = run(["git", "ls-tree", ref, candidate], cwd=repo_dir, check=False)
        out = proc.stdout.decode("utf-8").strip()
        if proc.returncode == 0 and out:
            parts = out.split()
            if len(parts) >= 3 and parts[1] == "commit":
                return parts[2]
    return ""


def is_text_file(local_rel: str, data: bytes) -> bool:
    if Path(local_rel).suffix.lower() in TEXT_EXTS:
        return True
    return b"\x00" not in data


def ensure_upstream_refs(upstream_dir: Path, upstream_url: str, from_ref: str, to_ref: str) -> None:
    need_refs: list[str] = []
    for ref in (from_ref, to_ref):
        if run(["git", "rev-parse", "--verify", f"{ref}^{{commit}}"], cwd=upstream_dir, check=False).returncode != 0:
            need_refs.append(ref)
    if not need_refs:
        return
    if not (upstream_dir / ".git").exists() and not (upstream_dir / "HEAD").exists():
        upstream_dir.mkdir(parents=True, exist_ok=True)
        run(["git", "init", "--bare"], cwd=upstream_dir)
        run(["git", "remote", "add", "origin", upstream_url], cwd=upstream_dir)
    refspecs = [f"refs/tags/{r}:refs/tags/{r}" for r in need_refs]
    run(["git", "fetch", "--depth=1", "--no-tags", "--filter=blob:none", "origin", *refspecs], cwd=upstream_dir)


def normalize_lf(data: bytes) -> bytes:
    return data.replace(b"\r\n", b"\n")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--from-ref", default="", help="Previous synced upstream tag/commit")
    parser.add_argument("--to-ref", required=True, help="Target upstream tag/commit")
    parser.add_argument("--upstream-dir", default="", help="Local or cached upstream git repo path")
    parser.add_argument("--upstream-url", default="https://github.com/kunkundi/crossdesk.git")
    parser.add_argument("--report-file", default="", help="Optional markdown report path")
    parser.add_argument("--status-file", default="", help="Optional JSON status output path")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    base_meta = json.loads(BASE_FILE.read_text(encoding="utf-8")) if BASE_FILE.is_file() else {}
    from_ref = args.from_ref or base_meta.get("tag", "")
    if not from_ref:
        raise SystemExit("Missing --from-ref and upstream-base.json tag")

    temp_dir_obj = None
    if args.upstream_dir:
        upstream_dir = Path(args.upstream_dir)
    else:
        temp_dir_obj = tempfile.TemporaryDirectory(prefix="crossdesk-upstream-")
        upstream_dir = Path(temp_dir_obj.name)

    try:
        ensure_upstream_refs(upstream_dir, args.upstream_url, from_ref, args.to_ref)
        from_commit = git_resolve_commit(upstream_dir, from_ref)
        to_commit = git_resolve_commit(upstream_dir, args.to_ref)

        diff_out = run(
            ["git", "diff", "--name-status", "-M", from_commit, to_commit],
            cwd=upstream_dir,
        ).stdout.decode("utf-8", errors="replace")

        added, updated_clean, merged_clean, renamed, conflicts, deleted_upstream = [], [], [], [], [], []

        with tempfile.TemporaryDirectory(prefix="crossdesk-merge-") as tmp_str:
            tmp_dir = Path(tmp_str)
            for line in diff_out.splitlines():
                if not line.strip():
                    continue
                parts = line.split("\t")
                status = parts[0].strip()
                if status.startswith("R") and len(parts) >= 3:
                    old_upstream_rel, upstream_rel = parts[1].strip(), parts[2].strip()
                    old_local_rel = map_upstream_path(old_upstream_rel)
                    local_rel = map_upstream_path(upstream_rel)
                    if not local_rel:
                        continue
                    base_upstream_rel = old_upstream_rel
                elif status.startswith("C") and len(parts) >= 3:
                    old_local_rel = None
                    upstream_rel = parts[2].strip()
                    local_rel = map_upstream_path(upstream_rel)
                    if not local_rel:
                        continue
                    base_upstream_rel = upstream_rel
                    status = "A"
                elif len(parts) >= 2:
                    old_local_rel = None
                    upstream_rel = parts[1].strip()
                    local_rel = map_upstream_path(upstream_rel)
                    if not local_rel:
                        continue
                    base_upstream_rel = upstream_rel
                else:
                    continue

                local_path = ROOT / local_rel
                old_local_path = (ROOT / old_local_rel) if old_local_rel else None

                if status == "D":
                    deleted_upstream.append(local_rel)
                    continue

                theirs_raw = git_show_blob(upstream_dir, to_commit, upstream_rel)
                if theirs_raw is None:
                    continue
                theirs = rewrite_content(local_rel, theirs_raw)

                if status.startswith("R") and old_local_path and old_local_path.exists() and not local_path.exists():
                    ours = old_local_path.read_bytes()
                    base_raw = git_show_blob(upstream_dir, from_commit, base_upstream_rel)
                    if base_raw is None:
                        if not args.dry_run:
                            local_path.parent.mkdir(parents=True, exist_ok=True)
                            local_path.write_bytes(theirs)
                            old_local_path.unlink()
                        renamed.append(f"{old_local_rel} -> {local_rel}")
                        continue
                    base = rewrite_content(local_rel, base_raw)
                    is_text = is_text_file(local_rel, ours) and is_text_file(local_rel, theirs)
                    if is_text:
                        ours_cmp = normalize_lf(ours)
                        base_cmp = normalize_lf(base)
                        theirs_cmp = normalize_lf(theirs)
                    else:
                        ours_cmp, base_cmp, theirs_cmp = ours, base, theirs

                    if ours_cmp == theirs_cmp or ours_cmp == base_cmp:
                        if not args.dry_run:
                            local_path.parent.mkdir(parents=True, exist_ok=True)
                            local_path.write_bytes(theirs_cmp if is_text else theirs)
                            old_local_path.unlink()
                        renamed.append(f"{old_local_rel} -> {local_rel}")
                        continue
                    if not is_text:
                        conflicts.append(f"{local_rel} (binary rename from {old_local_rel})")
                        continue
                    if not args.dry_run:
                        local_path.parent.mkdir(parents=True, exist_ok=True)
                        local_path.write_bytes(ours_cmp)
                        old_local_path.unlink()
                        base_tmp = tmp_dir / "base"
                        theirs_tmp = tmp_dir / "theirs"
                        base_tmp.write_bytes(base_cmp)
                        theirs_tmp.write_bytes(theirs_cmp)
                        merge_proc = run(
                            [
                                "git",
                                "merge-file",
                                "-L",
                                "local-pro",
                                "-L",
                                f"upstream-base ({from_ref})",
                                "-L",
                                f"upstream-new ({args.to_ref})",
                                str(local_path),
                                str(base_tmp),
                                str(theirs_tmp),
                            ],
                            cwd=ROOT,
                            check=False,
                        )
                        if merge_proc.returncode == 0:
                            renamed.append(f"{old_local_rel} -> {local_rel}")
                        else:
                            conflicts.append(f"{local_rel} (renamed from {old_local_rel})")
                    else:
                        renamed.append(f"{old_local_rel} -> {local_rel} (3-way)")
                    continue

                if status == "A" or not local_path.exists():
                    if not args.dry_run:
                        local_path.parent.mkdir(parents=True, exist_ok=True)
                        local_path.write_bytes(theirs)
                    added.append(local_rel)
                    continue

                base_raw = git_show_blob(upstream_dir, from_commit, base_upstream_rel)
                if base_raw is None:
                    if not args.dry_run:
                        local_path.write_bytes(theirs)
                    updated_clean.append(local_rel)
                    continue

                base = rewrite_content(local_rel, base_raw)
                ours = local_path.read_bytes()
                is_text = is_text_file(local_rel, ours) and is_text_file(local_rel, theirs)
                if is_text:
                    ours_cmp = normalize_lf(ours)
                    base_cmp = normalize_lf(base)
                    theirs_cmp = normalize_lf(theirs)
                else:
                    ours_cmp, base_cmp, theirs_cmp = ours, base, theirs

                if ours_cmp == theirs_cmp:
                    continue
                if ours_cmp == base_cmp:
                    if not args.dry_run:
                        local_path.write_bytes(theirs_cmp if is_text else theirs)
                    updated_clean.append(local_rel)
                    continue

                if not is_text:
                    conflicts.append(f"{local_rel} (binary)")
                    continue

                if args.dry_run:
                    merged_clean.append(f"{local_rel} (3-way)")
                    continue

                base_tmp = tmp_dir / "base"
                theirs_tmp = tmp_dir / "theirs"
                local_path.write_bytes(ours_cmp)
                base_tmp.write_bytes(base_cmp)
                theirs_tmp.write_bytes(theirs_cmp)
                merge_proc = run(
                    [
                        "git",
                        "merge-file",
                        "-L",
                        "local-pro",
                        "-L",
                        f"upstream-base ({from_ref})",
                        "-L",
                        f"upstream-new ({args.to_ref})",
                        str(local_path),
                        str(base_tmp),
                        str(theirs_tmp),
                    ],
                    cwd=ROOT,
                    check=False,
                )
                if merge_proc.returncode == 0:
                    merged_clean.append(local_rel)
                else:
                    conflicts.append(local_rel)

        new_minirtc = git_submodule_sha(upstream_dir, to_commit)
        cur_minirtc = base_meta.get("minirtc_commit", "")
        minirtc_changed = bool(new_minirtc and new_minirtc != cur_minirtc)
        if minirtc_changed and not args.dry_run:
            run(["git", "update-index", "--add", "--cacheinfo", f"160000,{new_minirtc},deps/minirtc"], cwd=ROOT)

        if not args.dry_run:
            new_meta = {
                "repo": base_meta.get("repo", "kunkundi/crossdesk"),
                "tag": args.to_ref,
                "commit": to_commit,
                "minirtc_commit": new_minirtc or cur_minirtc,
            }
            BASE_FILE.write_text(json.dumps(new_meta, indent=2) + "\n", encoding="utf-8")

        lines = [
            f"## 上游同步报告：{from_ref} -> {args.to_ref}",
            "",
            f"- 上游 Commit：`{to_commit[:12]}`",
            f"- `deps/minirtc`：`{cur_minirtc[:12]}` -> `{(new_minirtc or cur_minirtc)[:12]}`"
            + ("（已更新 gitlink）" if minirtc_changed else "（无变化）"),
            f"- 新增文件（{len(added)}）：{', '.join(added) if added else '无'}",
            f"- 重命名追踪合并（{len(renamed)}）：{', '.join(renamed) if renamed else '无'}",
            f"- 无冲突直更（{len(updated_clean)}）：{', '.join(updated_clean) if updated_clean else '无'}",
            f"- 三方自动合并（{len(merged_clean)}）：{', '.join(merged_clean) if merged_clean else '无'}",
            f"- **需人工解决冲突（{len(conflicts)}）**：{', '.join(conflicts) if conflicts else '无'}",
            f"- 上游删除（已保留本地，{len(deleted_upstream)}）：{', '.join(deleted_upstream) if deleted_upstream else '无'}",
        ]
        report = "\n".join(lines) + "\n"
        print(report)
        if args.report_file:
            Path(args.report_file).write_text(report, encoding="utf-8")
        if args.status_file:
            status_payload = {
                "from_ref": from_ref,
                "to_ref": args.to_ref,
                "has_conflicts": bool(conflicts),
                "conflicts": conflicts,
                "renamed": renamed,
            }
            Path(args.status_file).write_text(json.dumps(status_payload, indent=2) + "\n", encoding="utf-8")
        return 0
    finally:
        if temp_dir_obj is not None:
            temp_dir_obj.cleanup()


if __name__ == "__main__":
    raise SystemExit(main())
