import io
import json
import os
import shutil
import urllib.request
import zipfile

DEST = "app/src/main/assets/engine"
os.makedirs(DEST, exist_ok=True)

if os.path.exists(os.path.join(DEST, "eval.egev2")):
    print("eval.egev2 already present, skipping release download.")
    raise SystemExit(0)

print("eval.egev2 not found in git tree, fetching from latest Egaroucid GitHub release...")
req = urllib.request.Request(
    "https://api.github.com/repos/Nyanyan/Egaroucid/releases/latest",
    headers={"User-Agent": "EgaroucidMobile-CI"},
)
with urllib.request.urlopen(req, timeout=30) as resp:
    data = json.loads(resp.read().decode("utf-8"))

zip_url = None
for asset in data.get("assets", []):
    name = asset.get("name", "")
    if "Console" in name and name.endswith(".zip"):
        zip_url = asset["browser_download_url"]
        break
if not zip_url:
    for asset in data.get("assets", []):
        name = asset.get("name", "")
        if "Portable" in name and name.endswith(".zip"):
            zip_url = asset["browser_download_url"]
            break
if not zip_url:
    raise RuntimeError("No Console or Portable .zip asset found in latest Egaroucid release.")

print("Downloading:", zip_url)
with urllib.request.urlopen(
    urllib.request.Request(zip_url, headers={"User-Agent": "EgaroucidMobile-CI"}), timeout=180
) as zresp:
    zbytes = zresp.read()

extract_dir = "/tmp/egaroucid_rel"
os.makedirs(extract_dir, exist_ok=True)
with zipfile.ZipFile(io.BytesIO(zbytes)) as zf:
    zf.extractall(extract_dir)

copied = []
for root, _, files in os.walk(extract_dir):
    for fn in files:
        if fn.endswith((".egev2", ".egev", ".egbk3", ".egbk2", ".egbk")):
            src = os.path.join(root, fn)
            dst = os.path.join(DEST, fn)
            if not os.path.exists(dst):
                shutil.copy2(src, dst)
                copied.append(fn)

print("Copied resource files:", copied)
if not os.path.exists(os.path.join(DEST, "eval.egev2")):
    raise RuntimeError("eval.egev2 still missing after extracting release archive.")
