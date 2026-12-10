# Website downloads

The release workflow (`.github/workflows/release.yml` on `main` and `experimental`) puts each signed
build here. This is where PastaPlayer is downloaded from first; GitHub Releases is the backup.

| File | What it is |
|---|---|
| `stable.apk`, `stable.json` | PastaPlayer (from `main`) |
| `experimental.apk`, `experimental.json` | PastaPlayer Experimental (from `experimental`) |

Each `.json` is the version file that the website's download buttons and the app's in-app updater read:

```json
{
  "version": "0.1.0",
  "name": "PastaPlayer 0.1.0",
  "notes": "What's new, in Markdown",
  "apk": "stable.apk",
  "file": "PastaPlayer-0.1.0.apk",
  "sha256": "…",
  "page": "https://rigatoni534.github.io/PastaPlayer-Redux/"
}
```
