import os
from pathlib import Path
import re
import subprocess




def git(*args):
    return subprocess.check_output(["git", *args], text=True, encoding="utf-8").strip()


def calculate_version(base, message):
    version = re.fullmatch(r"v(\d+)\.(\d+)\.(\d+)", base)
    if version is None:
        raise ValueError(f"Expected stable version tag, got {base}")
    major, minor, patch = map(int, version.groups())
    subject = message.splitlines()[0]
    if re.match(r"^\w+(?:\([^)]*\))?!:", subject) or re.search(
        r"^BREAKING[ -]CHANGE:", message, re.MULTILINE
    ):
        return f"v{major + 1}.0.0"
    if re.match(r"^feat(?:\([^)]*\))?:", subject):
        return f"v{major}.{minor + 1}.0"
    if re.match(r"^fix(?:\([^)]*\))?:", subject):
        return f"v{major}.{minor}.{patch + 1}"
    raise ValueError("Release commit must use feat, fix or a breaking marker")


def main():
    base = git("describe", "--tags", "--abbrev=0", "--match", "v[0-9]*", "HEAD")
    message = git("log", "-1", "--format=%B")
    version = calculate_version(base, message)
    print(f"{base} + {message.splitlines()[0]} -> {version}")
    github_output = os.environ.get("GITHUB_OUTPUT")
    if github_output:
        with Path(github_output).open("a", encoding="utf-8") as output:
            output.write(f"version={version}\n")


if __name__ == "__main__":
    main()

