"""Apply our display-idle change to the pinned GPUI checkout on an isolated Windows runner."""
from pathlib import Path
import json
import os
import subprocess

REV = "59f72975a6f72f57caff72cf39f581afc50e80bf"
ROOT = Path(__file__).resolve().parents[1]


def output(*args):
    return subprocess.check_output(args, cwd=ROOT, encoding="utf-8").strip()


def main():
    if os.environ.get("GITHUB_ACTIONS") != "true" or os.environ.get("RUNNER_ENVIRONMENT") != "github-hosted":
        raise SystemExit("Only patch the disposable hosted builder, never a local Cargo cache")
    metadata = json.loads(output("cargo", "metadata", "--locked", "--format-version", "1",
                                 "--filter-platform", "x86_64-pc-windows-msvc"))
    package, = [p for p in metadata["packages"] if p["name"] == "gpui_windows"]
    if package["source"] != f"git+https://github.com/Kuddev/zed?rev={REV}#{REV}":
        raise SystemExit("Review the GPUI revision before applying the display fix")
    checkout = Path(package["manifest_path"]).resolve().parents[2]
    if output("git", "-C", checkout, "rev-parse", "HEAD") != REV:
        raise SystemExit("Wrong GPUI checkout")
    patch = ROOT / "scripts" / "gpui-display-idle.patch"
    command = ["git", "-C", checkout, "apply", "--ignore-space-change"]
    if subprocess.run(command + ["--reverse", "--check", patch], capture_output=True).returncode != 0:
        subprocess.run(command + ["--check", patch], check=True)
        subprocess.run(command + [patch], check=True)
    subprocess.run(command + ["--reverse", "--check", patch], check=True)
    policy = checkout / "crates/gpui_windows/src/display_idle.rs"
    harness = Path(os.environ["RUNNER_TEMP"]) / "display_test.rs"
    harness.write_text(f'#[path = r"{policy}"] mod display_idle;\n', encoding="utf-8")
    binary = harness.with_suffix(".exe")
    subprocess.run(["rustc", "--edition=2024", "--test", harness, "-o", binary], check=True)
    subprocess.run([binary], check=True)


if __name__ == "__main__":
    main()
